# 排行榜模块后端实现说明

本文记录「排行榜页面」后端的统计口径、Redis 缓存、定时刷新、Redisson 锁与只读接口。用户见 [用户模块文档](user-module.md)，专注会话见 [专注模块文档](focus-module.md)。

## 1. 接口

```http
GET /api/leaderboard?period=daily
Authorization: Bearer <accessToken>
```

- `period`：`daily` / `weekly`，缺省 `daily`。
- 当前用户只由访问令牌确定。
- 只读 Redis，不访问数据库。
- 成功直接返回榜单对象，不套 `data`。
- `period` 非法返回 `422 VALIDATION_ERROR`；Redis 不可用返回 `503 LEADERBOARD_UNAVAILABLE`。

响应字段：`period`、`periodLabel`、`participantCount`、`entries`、可选 `currentUserEntry`、可选 `currentUserPreviousEntry`。

条目字段：`userId`、`rank`、`nickname`、`avatarId`、`focusSeconds`、`focusMinutes`、`isCurrentUser`。不返回用户名、积分、连续天数、任务信息。

## 2. 统计口径

- 数据源：`focus_sessions` 全部状态会话；`running`、`paused`、自动暂停、`completed`、`terminated` 都计入。
- 按 `started_at` 归属周期，不拆分跨周期会话。
- 周期时区固定 `Asia/Shanghai`，数据库边界转换为 UTC：
  - 日榜：当天 00:00 至次日 00:00，`[start, end)`。
  - 周榜：本周一 00:00 至下周一 00:00。
- `focus_seconds = SUM(accumulated_seconds)`，按 `user_id` 聚合；`HAVING SUM(...) >= 60`。
- `running` 使用最后一次心跳已写入值，不额外补算。
- 任务专注和自由专注都计入；任务删除不影响已有会话。
- 排名按秒数降序；同分按 `user_id` 字典序倒序（Redis ZSet 同分顺序一致）。
- 前 10 名进入 `entries`；当前用户完整排名单独返回；参与人数为周期内 `>=60` 秒的去重用户数。
- 当前用户第 1 名不返回 `currentUserPreviousEntry`；无成绩/不足 60 秒不返回两个当前用户字段。
- 周期标签：日榜 `M月d日 EEEE`；周榜 `M月d日 - M月d日`。

## 3. 数据库

迁移：[`V7__add_leaderboard_index.sql`](../src/main/resources/db/migration/V7__add_leaderboard_index.sql)

```sql
CREATE INDEX idx_focus_sessions_started_user
    ON focus_sessions (started_at, user_id);
```

聚合 SQL 不筛选 `status`，关联 `users` 读取 `nickname`、`avatar_id`，按用户分组并 `HAVING SUM(accumulated_seconds) >= 60`。不新增排行榜表，不修改专注/任务/用户字段。

## 4. Redis 缓存

| 榜单 | ZSet | Hash |
| --- | --- | --- |
| 日榜 | `leaderboard:daily:zset:YYYY-MM-DD` | `leaderboard:daily:meta:YYYY-MM-DD` |
| 周榜 | `leaderboard:weekly:zset:weekStartDate` | `leaderboard:weekly:meta:weekStartDate` |

- ZSet 成员 `userId`、分值 `focusSeconds`，存储该周期全部有成绩用户。
- Hash 字段 `userId`，值为 `{"nickname":"...","avatarId":"..."}`，存储全部有成绩用户。
- TTL：日榜 2 天，周榜 14 天；刷新时写入临时 key 并设置同一 TTL。
- 读接口使用 `ZREVRANGE`、`ZCARD`、`ZREVRANK`、`ZREVRANGE` 取上一名、`HMGET` 批量取资料；不写 Redis。
- 任一 key 缺失返回 `200` 空榜；`entries = []`、`participantCount = 0`。
- Redis 连接失败/超时/命令失败返回 `503 LEADERBOARD_UNAVAILABLE`，不回退数据库。
- 个别用户元数据缺失：跳过该条目并记录日志；不访问数据库补齐。

## 5. 刷新任务

### 5.1 线程池

`LeaderboardExecutorConfig` 提供 `leaderboardExecutor`：

- core/max = 2，线程名前缀 `leaderboard-`。
- 有界队列容量 2；拒绝时由调度器捕获并跳过本轮。
- 应用关闭时等待任务完成，最多 30 秒。

### 5.2 定时器

`LeaderboardRefreshScheduler`：

- 日榜、周榜两个独立 `@Scheduled` 方法，默认每 20 秒，启动立即执行。
- 调度线程只提交任务；每个榜单用 `AtomicBoolean` 防止上一轮未完成时并行。
- 线程池拒绝时复位标记并记录日志；日榜/周榜失败互不影响。

### 5.3 Redisson 锁

- 日榜锁：`leaderboard:refresh:daily:lock`。
- 周榜锁：`leaderboard:refresh:weekly:lock`。
- `RedissonClientProvider` 懒加载客户端，Redis 暂不可用不阻止应用启动。
- `tryLock(0, 120s)`，获取失败立即跳过；`finally` 中仅持有者释放。
- 两把锁独立，日榜/周榜可并行。

### 5.4 单榜刷新

1. 获取本榜 Redisson 锁。
2. 计算上海时区周期，转换为 UTC 数据库边界。
3. 聚合全部状态会话，关联用户资料。
4. 元数据缺失用户跳过。
5. 写入唯一后缀临时 ZSet/Hash，设置 TTL。
6. Lua 脚本原子 `RENAME` 临时 ZSet→正式 ZSet、临时 Hash→正式 Hash。
7. `finally` 释放锁；失败清理临时 key，保留旧正式 key。

全量为空时使用 Lua 原子删除正式 key，下一次读为空榜。

## 6. 关键文件

- [LeaderboardController.java](../src/main/java/org/example/todobackend/module/leaderboard/controller/LeaderboardController.java)
- [LeaderboardServiceImpl.java](../src/main/java/org/example/todobackend/module/leaderboard/service/impl/LeaderboardServiceImpl.java)
- [LeaderboardRefreshServiceImpl.java](../src/main/java/org/example/todobackend/module/leaderboard/service/impl/LeaderboardRefreshServiceImpl.java)
- [LeaderboardRefreshScheduler.java](../src/main/java/org/example/todobackend/module/leaderboard/scheduler/LeaderboardRefreshScheduler.java)
- [LeaderboardMapper.java](../src/main/java/org/example/todobackend/module/leaderboard/mapper/LeaderboardMapper.java)
- [LeaderboardWindow.java](../src/main/java/org/example/todobackend/module/leaderboard/service/LeaderboardWindow.java)
- [RedissonClientProvider.java](../src/main/java/org/example/todobackend/module/leaderboard/redis/RedissonClientProvider.java)
- [LeaderboardExecutorConfig.java](../src/main/java/org/example/todobackend/module/leaderboard/config/LeaderboardExecutorConfig.java)

## 7. 配置

```yaml
app:
  leaderboard:
    refresh-interval-ms: ${LEADERBOARD_REFRESH_INTERVAL_MS:20000}
    initial-delay-ms: ${LEADERBOARD_INITIAL_DELAY_MS:0}
```

Redisson 复用 `spring.data.redis` 的 host/port/password/database/timeout 配置。

## 8. 测试

| 测试 | 覆盖内容 |
| --- | --- |
| `LeaderboardWindowTest` | 上海日/周边界、UTC 转换、标签、非法周期 |
| `LeaderboardServiceImplTest` | 前 10、当前用户、上一名、空缓存、元数据缺失、503、无 Redis 写 |
| `LeaderboardRefreshServiceImplTest` | 全量写入、TTL、Lua 替换、空榜清理、锁占用、数据库失败、元数据缺失 |
| `LeaderboardRefreshSchedulerTest` | 日/周独立提交、同榜跳过、拒绝复位 |
| `LeaderboardApiWebMvcTest` | 401/422/503、默认 daily、周榜、完整响应、省略字段 |

真实 MySQL + Redis + Redisson + 本机 jar 冒烟覆盖：14 人生成、前 10、当前第 14 名及上一名、周榜、TTL、读接口无写入、锁释放、测试数据清理。

集成测试默认跳过；Testcontainers 需要 Docker，Redis 需单独可用。
