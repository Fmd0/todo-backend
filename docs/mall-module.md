# 积分商城模块后端实现说明

本文记录「积分商城」模块在当前仓库中的实现方式、数据库结构、并发与积分规则。用户、令牌与 `users` 表见 [用户模块文档](user-module.md)。

## 1. 范围

已实现：

- `GET /api/mall/overview`：当前用户积分概况 + 全部礼品。
- `POST /api/mall/items/{itemId}/redemptions`：当前用户兑换礼品。
- `GET /api/mall/redemptions`：当前用户兑换记录。

未实现：管理员接口/角色、礼品写接口、积分调整接口、库存、限购、购物车、订单、支付、地址、物流、退款、取消、分页、搜索、筛选、访客积分。

## 2. 接口与响应

所有接口都要求 `Authorization: Bearer <accessToken>`；当前用户只由令牌确定，不接受 `userId`、`owner` 等归属参数。

### 2.1 商城概况

```http
GET /api/mall/overview
```

```json
{
  "profile": {
    "points": 36800,
    "todayEarned": 1800,
    "weekEarned": 12600
  },
  "items": [
    {
      "id": "makeup-card",
      "name": "补签卡",
      "description": "补回一次漏签，连续记录不断档",
      "emoji": "🎟️",
      "tone": "peach",
      "points": 2000,
      "tag": "限量"
    }
  ]
}
```

- 礼品按 `points` 升序、`id` 升序；`tag` 无值时省略。
- 不返回时间戳、库存、是否可兑换；不按余额过滤。
- 无礼品时 `items = []`，`profile` 仍返回。

### 2.2 兑换礼品

```http
POST /api/mall/items/makeup-card/redemptions
```

无请求体。成功 `201`：

```json
{
  "profile": {
    "points": 34800,
    "todayEarned": 1800,
    "weekEarned": 12600
  },
  "redemption": {
    "id": "a1b2c3d4-e5f6-4a7b-8c9d-0e1f2a3b4c5d",
    "itemId": "makeup-card",
    "name": "补签卡",
    "emoji": "🎟️",
    "tone": "peach",
    "points": 2000,
    "redeemedAt": "2026-11-26T05:00:00.000Z"
  }
}
```

- 价格以服务端当前 `mall_items.points` 为准。
- 余额不足返回 `409 INSUFFICIENT_POINTS`「积分不足」，不写任何记录。
- 礼品不存在/已删除返回 `404 MALL_ITEM_NOT_FOUND`「礼品不存在」。
- 兑换记录保存名称、emoji、底色、积分快照；后续礼品修改/删除不影响历史。
- 不提供幂等键；重复提交会在余额允许时生成多条记录并重复扣分。

### 2.3 兑换记录

```http
GET /api/mall/redemptions
```

返回当前用户记录数组，按 `redeemedAt` 倒序、`id` 倒序；无记录返回 `[]`。记录不包含用户 ID、订单、物流字段。

## 3. 积分模型

`point_transactions` 是积分唯一事实来源；不修改 `users` 表，不创建 `user_points` 表。

- `points` = 当前用户全部流水 `amount` 之和。
- `todayEarned` / `weekEarned` = Asia/Shanghai 自然日/自然周内正向 `focus_reward` 流水之和。
- 管理员调整（`admin_adjustment`）与兑换扣减（`redeem`）不计入今日/本周获得。
- 流水只追加；余额不得为负。
- 同一用户的积分写入必须串行化。兑换通过用户模块 `UserService.lockUser` 锁定 `users` 行，事务使用 `READ_COMMITTED`。
- 专注模块后续写入 `focus_reward`、管理员调整流水时，也必须先锁定同一用户行。
- V8 起 `point_transactions.source_event_id` 为可空唯一字段；`focus_reward` 流水必须由专注奖励消费者填写事件 ID，其他原因保持空。

## 4. 数据库

迁移脚本：[`V3__create_mall_tables.sql`](../src/main/resources/db/migration/V3__create_mall_tables.sql)

### `mall_items`

- `id` 1–64 字符，小写字母/数字/连字符；主键。
- `name` 1–50、`description` 1–200、`emoji` 1–32、`tag` 1–20 或 NULL（码点）。
- `tone` 六值：`peach`、`sky`、`lilac`、`lime`、`sand`、`stone`。
- `points > 0`；`created_at` / `updated_at` 仅管理员维护，不返回。
- 索引 `(points, id)` 用于列表排序。

### `point_transactions`

| 列 | 说明 |
| --- | --- |
| `id` | UUID v4 主键 |
| `user_id` | 外键 `users.id`，不可变 |
| `amount` | BIGINT，不能为 0 |
| `reason` | `focus_reward` / `redeem` / `admin_adjustment` |
| `reference_id` | 兑换记录 ID / 专注会话 ID / 管理员调整可空 |
| `note` | 管理员备注，≤200 码点，可空 |
| `created_at` | UTC |

索引 `(user_id, created_at, id)`；只追加，不更新、不删除。

### `redeemed_gifts`

| 列 | 说明 |
| --- | --- |
| `id` | UUID v4 主键 |
| `user_id` | 外键 `users.id`，不可变 |
| `item_id` | 兑换时礼品 ID，不建外键 |
| `item_name` / `item_emoji` / `item_tone` | 兑换时快照 |
| `points_spent` | 实际扣除积分，>0 |
| `redeemed_at` | UTC |

索引 `(user_id, redeemed_at, id)`；不提供更新/删除接口。

## 5. 关键实现

- [MallController.java](../src/main/java/org/example/todobackend/module/mall/controller/MallController.java)
- [MallServiceImpl.java](../src/main/java/org/example/todobackend/module/mall/service/impl/MallServiceImpl.java)
- [PointTransactionMapper.java](../src/main/java/org/example/todobackend/module/mall/mapper/PointTransactionMapper.java)

兑换事务顺序：

1. `UserService.lockUser(userId)` 锁定用户行并校验用户存在；
2. `SELECT ... FOR UPDATE` 锁定礼品行；
3. 汇总当前余额，校验是否足够；
4. 写 `redeemed_gifts` 快照；
5. 写 `point_transactions`，`amount = -points`、`reason = redeem`、`reference_id = 兑换记录 ID`；
6. 重新汇总并返回最新 profile 与兑换记录。

任一步失败整体回滚；并发兑换不会透支。

## 6. 测试

| 测试 | 覆盖内容 |
| --- | --- |
| `MallServiceTest` | 概况、时区边界、兑换快照、余额不足、404、并发锁调用、负余额 |
| `MallApiWebMvcTest` | 200/201/401/404/409、JSON 结构、tag 省略、无归属字段 |
| `MallApiIntegrationTest` | Testcontainers + MySQL：兑换、并发、快照、隔离、积分汇总、数据库约束 |

集成测试默认跳过，设置 `RUN_INTEGRATION_TESTS=true` 后运行；测试数据只使用 Testcontainers 临时库。

## 7. 测试数据规范

遵循 `CLAUDE.md` 10.1：禁止删库、删表、清表或删除/修改既有数据；只新增带 `it_`/`it-` 前缀和随机后缀的测试数据，测试后按主键精确清理本次新增数据。管理员维护礼品时也应使用明确的新 ID，不复用已删除 ID。


## 8. 礼品初始化数据

初始/演示礼品建议放在：

```text
src/main/resources/db/migration/V4__seed_mall_items.sql
```

Flyway 启动时会扫描 `db/migration`；如果 `flyway_schema_history` 中还没有版本 `4`，会自动执行这个脚本一次，不需要额外配置。

SQL 使用幂等写法，已有的礼品 ID 不会被覆盖：

```sql
INSERT INTO mall_items (id, name, description, emoji, tone, points, tag)
VALUES
    ('makeup-card', '补签卡', '补回一次漏签，连续记录不断档', '🎟️', 'peach', 2000, '限量'),
    ('coffee-coupon', '咖啡券', '兑换一杯咖啡', '☕', 'sand', 500, NULL)
ON DUPLICATE KEY UPDATE id = id;
```

注意：

- 不要把初始化 SQL 放到前端项目；前端只负责提供礼品数据/`VALUES` 列表，Flyway 脚本必须留在后端仓库。
- 不要创建空的 `V4` 再事后补内容。空的 `V4` 一旦被 Flyway 记录，后续修改会触发 checksum 校验失败；新内容应写入 `V5`，或使用下面的可重复迁移。
- 如果希望开发期反复调整种子数据，可使用 `R__seed_mall_items.sql`。Flyway 会在脚本 checksum 变化时重新执行；配合 `ON DUPLICATE KEY UPDATE id = id` 只新增缺失礼品，不覆盖管理员修改。
- 如果这些数据只用于本地/演示，不想进入生产，可放到 `src/main/resources/db/seed/V4__seed_mall_items.sql`，只在 dev/local profile 的 `spring.flyway.locations` 中加入 `classpath:db/seed`。
- 礼品 ID 必须符合 `^[a-z0-9-]{1,64}$`，`tone` 只能是 6 个枚举值，`points > 0`，名称/说明/emoji/tag 长度按第 4 节约束。
