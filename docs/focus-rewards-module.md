# 个人专注统计、连续天数与奖励 outbox

本文覆盖 `focus-backend-spec-v2.md` 中“不写积分、连续天数、消息”的限制；专注会话接口、状态机与结算规则仍以 [专注模块文档](focus-module.md) 为准。

## 1. 接口

### 1.1 当前自然周专注统计

```http
GET /api/users/me/focus-stats/weekly
Authorization: Bearer <accessToken>
```

- 上海时区当前周，周一 00:00 至下周一 00:00，左闭右开。
- 按 `focus_sessions.started_at` 归属日期；全部状态计入；跨日会话归入开始日。
- 返回固定 7 天；无数据补 0。
- `totalMinutes = floor(totalSeconds / 60)`。
- `previousWeekTotalSeconds` 为上一周同口径合计。
- 直接查数据库，不读 Redis，不修改数据。

响应：

```json
{
  "weekStart": "2026-11-23",
  "weekEnd": "2026-11-29",
  "totalSeconds": 12345,
  "totalMinutes": 205,
  "previousWeekTotalSeconds": 10450,
  "days": [
    { "date": "2026-11-23", "focusSeconds": 1800, "focusMinutes": 30 }
  ]
}
```

### 1.2 有效连续专注天数

```http
GET /api/users/me/focus-streak
Authorization: Bearer <accessToken>
```

- 返回 `currentStreakDays`、`lastQualifiedDate`、`todayFocusSeconds`、`todayQualified`、`todayTargetSeconds=120`。
- `lastQualifiedDate` 为今天或昨天时保留存储天数；早于昨天返回 0；无记录返回 0 与 null。
- 只读数据库，不重置、不补签。

## 2. 数据库

迁移：[`V8__add_focus_rewards_and_stats.sql`](../src/main/resources/db/migration/V8__add_focus_rewards_and_stats.sql)

- `focus_outbox`：事务性奖励事件，`(status, created_at)` 索引。
- `point_transactions.source_event_id`：可空，唯一索引；`focus_reward` 必填，其他原因为空。
- `user_focus_daily`：`(user_id, focus_date)` 主键，累计秒数、`qualified`、`qualified_at`。
- `user_focus_streaks`：`user_id` 主键，当前连续天数、最近达标日期。
- `focus_sessions` 增加 `(user_id, started_at)` 索引。

不新增 `users.points`、`users.streak_days`、`user_points`。

## 3. 结算与 outbox

专注结算事务中，`FocusServiceImpl` 负责更新会话累计值与时间字段；`FocusOutboxRecorder` 只负责记录事件，不修改会话：

1. `deltaSeconds > 0` 时插入 `focus_outbox`；
2. 事件 `eventId` 生成后不变；`settledAt` 为服务端结算时间。

产生事件的位置：

| 操作 | cause |
| --- | --- |
| 心跳结算 | `heartbeat` |
| 暂停结算 | `pause` |
| 完成结算 | `complete` |
| 运行中终止 | `terminate` |
| 开始新会话替换旧运行会话 | `start_replaced` |
| 任务缺失导致终止 | `task_deleted` |

`resume`、新会话创建、自动暂停、终态重复调用、`deltaSeconds = 0` 均不产生事件。

outbox 插入与会话/任务更新同一事务；插入失败整体回滚。专注接口不直接调用 Kafka。

## 4. Outbox 发布器

- 专属 `TaskScheduler` Bean：`focusOutboxTaskScheduler`，`ThreadPoolTaskScheduler`，线程数 1，线程名前缀 `focus-outbox-`，由 `FocusSchedulerConfig` 提供。
- `@Scheduled(scheduler = "focusOutboxTaskScheduler", fixedDelayString = "1000")`。
- `@SchedulerLock(name = "focus-outbox-publish", lockAtMostFor = 10m)`：多实例部署时同一时刻只有一个实例执行发布。
- 每轮读取全部 `pending`，按 `created_at,event_id` 升序。
- Kafka key 为 `userId`；发送成功置 `sent`、`sent_at`；失败仅 `attempts+1` 并停止本轮剩余事件。
- 已发送事件 7 天后清理；清理失败不影响业务。
- Kafka 发送成功但标记失败时，下一轮重复发送，由消费者兜底。

Kafka 配置：

- 地址 `localhost:9092`（可用 `KAFKA_BOOTSTRAP_SERVERS` 覆盖）
- topic `focus.settled`
- consumer group `focus-reward-consumer`
- 生产者 `enable.idempotence=true`、`acks=all`、`retries>0`、`max.in.flight.requests.per.connection=5`
- 消费者关闭自动提交，事务成功后手动 ack

## 5. 消费者

`FocusRewardConsumer` 解析事件，`FocusRewardConsumerService` 在同一数据库事务内：

1. 锁定用户行（与兑换相同的锁顺序）。
2. `MallService.addFocusReward` 插入 `point_transactions`：
   - `amount = deltaSeconds × 10`
   - `reason = focus_reward`
   - `reference_id = sessionId`
   - `source_event_id = eventId`
3. 若 `source_event_id` 唯一冲突，返回重复，不更新每日/连续天数；ack。
4. 累加 `user_focus_daily`；首次从 `<120` 到 `>=120` 时置 `qualified=true`、写 `qualified_at`。
5. 首次达标时按 `last_qualified_date` 更新 `user_focus_streaks`：
   - 昨天达标：`+1`
   - 空或早于昨天：重置为 1
   - 今天：不增加
   - 晚于今天：记录乱序日志，不增加
6. 提交事务后 ack；失败不 ack，Kafka 重投。

`deltaSeconds <= 0` 直接 ack；格式错误/非法事件 ack 并记录日志。

## 6. 关键文件

- [FocusStatsController.java](../src/main/java/org/example/todobackend/module/focus/controller/FocusStatsController.java)
- [FocusStatsServiceImpl.java](../src/main/java/org/example/todobackend/module/focus/service/impl/FocusStatsServiceImpl.java)
- [FocusOutboxRecorder.java](../src/main/java/org/example/todobackend/module/focus/outbox/FocusOutboxRecorder.java)
- [FocusOutboxPublisher.java](../src/main/java/org/example/todobackend/module/focus/outbox/FocusOutboxPublisher.java)
- [FocusSchedulerConfig.java](../src/main/java/org/example/todobackend/module/focus/config/FocusSchedulerConfig.java)
- [FocusRewardConsumer.java](../src/main/java/org/example/todobackend/module/focus/reward/FocusRewardConsumer.java)
- [FocusRewardConsumerService.java](../src/main/java/org/example/todobackend/module/focus/reward/FocusRewardConsumerService.java)
- [FocusWeekWindow.java](../src/main/java/org/example/todobackend/module/focus/service/FocusWeekWindow.java)
- [V8 migration](../src/main/resources/db/migration/V8__add_focus_rewards_and_stats.sql)

## 7. 配置

```yaml
spring:
  kafka:
    bootstrap-servers: ${KAFKA_BOOTSTRAP_SERVERS:localhost:9092}
    producer:
      acks: all
      retries: 3
      properties:
        enable.idempotence: true
        max.in.flight.requests.per.connection: 5
    consumer:
      group-id: focus-reward-consumer
      enable-auto-commit: false
    listener:
      ack-mode: manual
app:
  focus:
    outbox:
      enabled: ${FOCUS_OUTBOX_ENABLED:true}
    kafka:
      topic: ${FOCUS_KAFKA_TOPIC:focus.settled}
      consumer-group: ${FOCUS_KAFKA_CONSUMER_GROUP:focus-reward-consumer}
```

测试 profile 关闭 `outbox` 和 Kafka listener，避免测试依赖外部 Kafka。

ShedLock 与超时扫描共用 Redis，键格式 `shedlock:<environment>:<lockName>`；`environment` 由 `SCHEDULER_LOCK_ENVIRONMENT` 配置，多环境共用 Redis 时必须区分。锁只保证多实例调度互斥，不替代 `source_event_id` 幂等与数据库条件更新。发布器只由定时任务调用，因此不再叠加 Redisson 业务锁。

## 8. 测试

- `FocusStatsServiceImplTest`：周 7 天、上一周、空数据、有效/过期连续天数。
- `FocusRewardConsumerServiceTest`：119/120、同日均不重复、昨天累加、断签重置、乱序、重复事件。
- `FocusOutboxRecorderTest`：正增量写事件且不修改会话、零增量不写、插入失败抛出。
- `FocusOutboxPublisherTest`：发送并置 sent、失败 attempts 并停止本轮、成功后清理已发送事件。
- `ScheduledTaskAnnotationsTest`：所有定时任务必须绑定专属 scheduler 并配置唯一 ShedLock 锁。
- `FocusRewardConsumerTest`：合法 ack、非法 delta、服务失败不 ack、坏 JSON ack。
- `FocusStatsApiWebMvcTest`：401、周统计、连续天数。
- 真实 MySQL + Redis + Kafka 冒烟覆盖：120 秒达标、积分 10 倍、日汇总、连续天数、119 秒不达标、`start_replaced`、暂停终止零增量、outbox sent、mall 积分可见。
