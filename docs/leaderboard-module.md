# 排行榜模块后端实现说明

本文记录「排行榜页面」后端的统计口径、Redis 缓存、定时刷新、ShedLock 调度互斥与只读接口。用户见 [用户模块文档](user-module.md)，专注会话见 [专注模块文档](focus-module.md)。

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
- 任务专注和自由专注都计入；活跃专注期间禁止删除任务，任务终态后可删除且不影响历史会话。
- 排名按秒数降序；同分按达成时间升序（取周期内最后一段有效会话的 `COALESCE(ended_at, last_heartbeat_at)` 最大值，先达成者优先）；秒级时间仍相同则按 `user_id` 字典序倒序（Redis ZSet 同分 member 顺序）。
- 前 10 名进入 `entries`；当前用户完整排名单独返回；参与人数为周期内 `>=60` 秒的去重用户数。
- 当前用户第 1 名不返回 `currentUserPreviousEntry`；无成绩/不足 60 秒不返回两个当前用户字段。
- 周期标签：日榜 `M月d日 EEEE`；周榜 `M月d日 - M月d日`。

## 3. 数据库

迁移：[`V7__add_leaderboard_index.sql`](../src/main/resources/db/migration/V7__add_leaderboard_index.sql)

```sql
CREATE INDEX idx_focus_sessions_started_user
    ON focus_sessions (started_at, user_id);
```

聚合 SQL 不筛选 `status`，关联 `users` 读取 `nickname`、`avatar_id`，按用户分组并 `HAVING SUM(accumulated_seconds) >= 60`；同时聚合 `tie_at = MAX(COALESCE(ended_at, last_heartbeat_at))` 供同分排序使用。不新增排行榜表，不修改专注/任务/用户字段。

## 4. Redis 缓存

| 榜单 | ZSet | Hash |
| --- | --- | --- |
| 日榜 | `leaderboard:daily:zset:YYYY-MM-DD` | `leaderboard:daily:meta:YYYY-MM-DD` |
| 周榜 | `leaderboard:weekly:zset:weekStartDate` | `leaderboard:weekly:meta:weekStartDate` |

- ZSet 成员 `userId`，分值为复合分值 `focusSeconds * 1000000 + (windowSeconds - tieOffsetSeconds)`：`focusSeconds` 为主排序，`tieOffsetSeconds` 为达成时间相对周期起点的偏移秒数（裁剪到窗口内），先达成者分值更高；存储该周期全部有成绩用户。
- Hash 字段 `userId`，值为 `{"nickname":"...","avatarId":"..."}`，存储全部有成绩用户。
- TTL：日榜 2 天，周榜 14 天；刷新时写入临时 key 并设置同一 TTL。
- 读接口使用 `ZREVRANGE`、`ZCARD`、`ZREVRANK`、`ZREVRANGE` 取上一名、`HMGET` 批量取资料；分值为复合分值时通过整数除法还原 `focusSeconds`；不写 Redis。
- 任一 key 缺失返回 `200` 空榜；`entries = []`、`participantCount = 0`。
- Redis 连接失败/超时/命令失败返回 `503 LEADERBOARD_UNAVAILABLE`，不回退数据库。
- 个别用户元数据缺失：跳过该条目并记录日志；不访问数据库补齐。

## 5. 刷新任务

### 5.1 专属调度线程池

`LeaderboardSchedulerConfig` 提供两个单线程 `ThreadPoolTaskScheduler`，分别绑定日榜和周榜：

- 日榜：`leaderboardDailyTaskScheduler`，线程名前缀 `leaderboard-daily-`。
- 周榜：`leaderboardWeeklyTaskScheduler`，线程名前缀 `leaderboard-weekly-`。
- 应用关闭时等待当前刷新完成，最多 30 秒。
- 两个榜单线程隔离，日榜聚合不会阻塞周榜。

### 5.2 定时器与 ShedLock

`LeaderboardRefreshScheduler`：

- 日榜、周榜两个独立 `@Scheduled` 方法，通过 `scheduler` 属性绑定上面的专属线程池，默认每 20 秒触发，启动立即执行。
- 刷新在调度线程内同步执行；`fixedDelay` 保证同一实例上一轮结束后才进入下一轮。
- 每个方法标注 `@SchedulerLock`：
  - 日榜锁名 `leaderboard-refresh-daily`。
  - 周榜锁名 `leaderboard-refresh-weekly`。
  - `lockAtMostFor=5m`、`lockAtLeastFor=5s`；多实例同时触发时只有一个实例执行，其余实例直接跳过本轮，且 5 秒内不会重复刷新。
- 刷新异常被捕获并记录日志，日榜/周榜互不影响。

### 5.3 并发与幂等

- 多实例互斥由调度入口的 ShedLock 统一保证，刷新服务不再额外获取 Redisson 业务锁。
- 日榜、周榜锁名独立，两个榜单仍可并行刷新。
- 刷新先写临时 key 再 Lua 原子替换，重复执行不会暴露半成品；失败保留旧正式 key。
- 当前刷新服务只由定时任务调用；若未来新增直接调用入口，需要重新评估并发控制。

### 5.4 单榜刷新

1. 计算上海时区周期，转换为 UTC 数据库边界。
2. 聚合全部状态会话，关联用户资料。
3. 元数据缺失用户跳过。
4. 写入唯一后缀临时 ZSet/Hash，设置 TTL。
5. Lua 脚本原子 `RENAME` 临时 ZSet→正式 ZSet、临时 Hash→正式 Hash。
6. `finally` 清理临时 key；失败保留旧正式 key。

全量为空时使用 Lua 原子删除正式 key，下一次读为空榜。

## 6. 关键文件

- [LeaderboardController.java](../src/main/java/org/example/todobackend/module/leaderboard/controller/LeaderboardController.java)
- [LeaderboardServiceImpl.java](../src/main/java/org/example/todobackend/module/leaderboard/service/impl/LeaderboardServiceImpl.java)
- [LeaderboardRefreshServiceImpl.java](../src/main/java/org/example/todobackend/module/leaderboard/service/impl/LeaderboardRefreshServiceImpl.java)
- [LeaderboardRefreshScheduler.java](../src/main/java/org/example/todobackend/module/leaderboard/scheduler/LeaderboardRefreshScheduler.java)
- [LeaderboardMapper.java](../src/main/java/org/example/todobackend/module/leaderboard/mapper/LeaderboardMapper.java)
- [LeaderboardWindow.java](../src/main/java/org/example/todobackend/module/leaderboard/service/LeaderboardWindow.java)
- [LeaderboardSchedulerConfig.java](../src/main/java/org/example/todobackend/module/leaderboard/config/LeaderboardSchedulerConfig.java)

## 7. 配置

```yaml
app:
  scheduling:
    lock:
      environment: ${SCHEDULER_LOCK_ENVIRONMENT:${spring.application.name:todo-backend}}
  leaderboard:
    refresh-interval-ms: ${LEADERBOARD_REFRESH_INTERVAL_MS:20000}
    initial-delay-ms: ${LEADERBOARD_INITIAL_DELAY_MS:0}
```

ShedLock 使用 Redis，键格式为 `shedlock:<environment>:<lockName>`。多套环境共用同一 Redis 时，必须通过 `SCHEDULER_LOCK_ENVIRONMENT` 区分。

## 8. 测试

| 测试 | 覆盖内容 |
| --- | --- |
| `LeaderboardWindowTest` | 上海日/周边界、UTC 转换、标签、非法周期 |
| `LeaderboardScoreTest` | 复合分值编码、同分达成时间先后、窗口裁剪与编码范围校验 |
| `LeaderboardServiceImplTest` | 前 10、当前用户、上一名、空缓存、元数据缺失、503、无 Redis 写 |
| `LeaderboardRefreshServiceImplTest` | 全量写入、同分达成时间编码、TTL、Lua 替换、空榜清理、数据库失败、元数据缺失 |
| `LeaderboardRefreshSchedulerTest` | 日/周独立执行、单榜失败隔离 |
| `ScheduledTaskAnnotationsTest` | 所有 `@Scheduled` 方法均绑定专属 scheduler 且配置唯一 ShedLock 锁 |
| `SchedulingConfigTest` | ShedLock 代理生效、专属 scheduler Bean 可被 `@Scheduled` 解析、锁获取成功才执行 / 锁占用时跳过 |
| `LeaderboardApiWebMvcTest` | 401/422/503、默认 daily、周榜、完整响应、省略字段 |

真实 MySQL + Redis + 本机 jar 冒烟覆盖：14 人生成、前 10、当前第 14 名及上一名、周榜、TTL、读接口无写入、测试数据清理。

集成测试默认跳过；Testcontainers 需要 Docker，Redis 需单独可用。
