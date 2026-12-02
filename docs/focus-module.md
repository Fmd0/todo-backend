# 专注模式后端实现说明

本文记录「专注模式」模块的接口、状态机、结算规则、锁顺序、自动暂停与活跃会话查询实现。用户与令牌见 [用户模块文档](user-module.md)，任务实体见 [任务模块文档](task-module.md)。

> 本文原先“不写积分、连续天数、消息”的限制已由 [个人专注统计与奖励 outbox](focus-rewards-module.md) 覆盖；会话接口、状态与结算规则仍以本文为准。

## 1. 接口

所有接口都需要 `Authorization: Bearer <accessToken>`，当前用户只由令牌确定。

| 方法 | 路径 | 成功状态 |
| --- | --- | --- |
| `POST` | `/api/focus-sessions/start` | 201 |
| `GET` | `/api/focus-sessions/active` | 200 |
| `POST` | `/api/focus-sessions/{id}/heartbeat` | 200 |
| `POST` | `/api/focus-sessions/{id}/pause` | 200 |
| `POST` | `/api/focus-sessions/{id}/resume` | 200 |
| `POST` | `/api/focus-sessions/{id}/terminate` | 200 |
| `POST` | `/api/focus-sessions/{id}/complete` | 200 |

不提供查询历史列表、实时推送、管理员接口。

### 会话对象

```json
{
  "id": "a1b2c3d4-e5f6-4a7b-8c9d-0e1f2a3b4c5d",
  "taskId": "5f0c2a7e-8b1d-4c3e-9a2f-0d6b7c8e9f10",
  "status": "running",
  "plannedSeconds": 1800,
  "accumulatedSeconds": 600,
  "taskCompleted": false,
  "startedAt": "2026-11-27T05:00:00.000Z",
  "endedAt": null,
  "endReason": null,
  "serverTime": "2026-11-27T05:10:00.000Z"
}
```

不返回 `userId`、`lastResumeAt`、`lastHeartbeatAt`、`pauseStartedAt` 等内部字段。

### 活跃会话查询

`GET /api/focus-sessions/active` 返回：

```json
{
  "session": { "...": "FocusSession" },
  "task": {
    "id": "5f0c2a7e-8b1d-4c3e-9a2f-0d6b7c8e9f10",
    "title": "写周报",
    "emoji": "📝",
    "iconTone": "afternoon",
    "durationMinutes": 30,
    "focusedSeconds": 600,
    "completed": false
  }
}
```

- 以 `user_active_focus` 指针为准，只返回 `running` / `paused` 会话；无活跃会话返回 `200` 和 `{"session": null, "task": null}`。
- 指针指向不存在或终态会话时按无活跃会话返回，**只读**，不修复指针。
- 自由专注或任务不存在时 `task = null`、`session.taskCompleted = false`。
- 任务摘要只读，字段固定为 `id`、`title`、`emoji`（无值省略）、`iconTone`、`durationMinutes`、`focusedSeconds`、`completed`；`task.completed` 与 `session.taskCompleted` 一致。
- 查询不结算、不改变状态、不删除指针。

## 2. 状态与结算

状态：`running`、`paused`、`completed`、`terminated`。

结束原因：`normal`、`user_terminated`、`new_session`、`task_deleted`。

- 所有结算使用服务端时间；一次请求只取一次，响应返回 `serverTime`。
- 运行段结算：`delta = min(max(0, floor((now-lastResumeAt)/1s)), planned-accumulated)`；`lastResumeAt += delta`，`lastHeartbeatAt = now`。
- 不足 1 秒的余量在心跳时保留；暂停、终止、完成时不再累计。
- 达到计划时长：心跳/暂停返回 `completed`/`normal`；终止仍按 `user_terminated` 结束。
- 完成容差：`max(1, plannedSeconds - 2)`；不足返回 `409 FOCUS_NOT_COMPLETE`，不写会话、任务或指针。
- `paused` 调用完成返回 `409 FOCUS_NOT_RUNNING`；任务缺失优先，按 `task_deleted` 终止。
- 终态操作幂等：再次调用任何操作返回当前终态，不重复结算或更新任务。

## 3. 任务结算

- 任务专注通过 `TaskService.settleFocus` 在同一事务内锁定任务并累加 `focused_seconds`。
- 任务当前 `durationMinutes × 60` 为完成阈值；达到时置 `completed = true`，刷新 `updated_at`。
- `delta = 0` 只做任务存在性检查与锁定，不更新任务。
- 任务缺失时，会话按 `task_deleted` 终止；不重建任务，不更新任务。
- 任务完成与会话完成相互独立；`plannedSeconds` 小于剩余任务时长时，会话可完成而 `taskCompleted = false`。

## 4. 并发与锁顺序

全局顺序：

```text
用户行 → 会话行 → 任务行 → 活跃指针行
```

- `start`：锁用户 → 锁旧会话 → 结算旧会话/更新旧任务 → 只读校验新任务（不锁新任务）→ 删除旧指针 → 创建新会话/指针；同一事务只锁旧任务，避免同时持有两个任务锁。
- 心跳、暂停、继续、终止、完成：锁会话 → 任务 → 指针。
- 自动暂停扫描：锁单个会话 → 置 `paused`；不锁任务、不锁用户、不删除指针；每个会话独立事务。
- 删除指针必须使用 `user_id + session_id` 条件。
- 同一用户 `start` 由用户行锁串行化；指针唯一约束作为兜底，冲突返回 `409 FOCUS_SESSION_CONFLICT`。

## 5. 心跳超时自动暂停

- 每 10 秒扫描一次，读取全部符合条件 `status = running AND last_heartbeat_at < now - 20s` 的会话（严格超过 20 秒）。
- `paused` 不参与扫描；不会再次暂停或自动恢复。
- 每条会话独立事务：锁定会话、重新校验 `running` 且仍超阈值、置 `paused`、`pause_started_at = now`。
- **不结算、不更新任务、不设置 `ended_at`/`end_reason`、不删除活跃指针**；`accumulated_seconds`、任务 `focused_seconds`/`completed`/`updated_at` 停留在最后一次心跳结算结果。
- 自动暂停后的会话仍是活跃会话：活跃查询返回它，可 `resume`、`terminate`，也可被新的 `start` 按 `new_session` 终止。
- 多实例互斥由调度入口的 ShedLock 负责；数据库更新仍带 `status = running` 条件保证幂等。

## 6. 数据库

迁移：

- [`V5__create_focus_tables.sql`](../src/main/resources/db/migration/V5__create_focus_tables.sql)
- [`V6__remove_focus_timeout_status.sql`](../src/main/resources/db/migration/V6__remove_focus_timeout_status.sql)

`focus_sessions`：

- `id`、`user_id`（FK users）、`task_id`（逻辑引用 tasks，不建 FK）、`status`、`planned_seconds`、`accumulated_seconds`、`started_at`、`last_resume_at`、`last_heartbeat_at`、`pause_started_at`、`ended_at`、`end_reason`。
- 索引 `(user_id, status)`、`(status, last_heartbeat_at)`、`task_id`。
- CHECK：状态仅 `running/paused/completed/terminated`；结束原因仅四个；活跃/终态字段一致；暂停字段一致。
- V6 删除 `timeout` / `heartbeat_timeout` 约束，并把历史 `timeout` 记录转为 `paused`；为每个用户最近一条历史记录补活跃指针（不覆盖已有活跃指针）。

`user_active_focus`：

- `user_id` 主键（一个用户最多一个活跃会话）、`session_id` 唯一（FK focus_sessions）、`updated_at`。
- 活跃会话进入终态时删除指针；自动暂停保留指针。

## 7. 关键文件

- [FocusController.java](../src/main/java/org/example/todobackend/module/focus/controller/FocusController.java)
- [FocusServiceImpl.java](../src/main/java/org/example/todobackend/module/focus/service/impl/FocusServiceImpl.java)
- [FocusSessionUtils.java](../src/main/java/org/example/todobackend/module/focus/service/impl/FocusSessionUtils.java)
- [FocusTimeoutScanner.java](../src/main/java/org/example/todobackend/module/focus/scheduler/FocusTimeoutScanner.java)
- [FocusSchedulerConfig.java](../src/main/java/org/example/todobackend/module/focus/config/FocusSchedulerConfig.java)
- [FocusTimeoutServiceImpl.java](../src/main/java/org/example/todobackend/module/focus/service/impl/FocusTimeoutServiceImpl.java)
- [ActiveFocusResponse.java](../src/main/java/org/example/todobackend/module/focus/dto/ActiveFocusResponse.java)
- [FocusTaskSummary.java](../src/main/java/org/example/todobackend/module/task/dto/FocusTaskSummary.java)
- [TaskService.java](../src/main/java/org/example/todobackend/module/task/service/TaskService.java)（`settleFocus` / `findFocusTask` / `findFocusTaskSummary`）

## 8. 配置

```yaml
spring:
  data:
    redis:
      host: ${REDIS_HOST:127.0.0.1}
      port: ${REDIS_PORT:6379}
      password: ${REDIS_PASSWORD:}
app:
  focus:
    timeout-scan:
      enabled: ${FOCUS_TIMEOUT_SCAN_ENABLED:true}
      interval-ms: ${FOCUS_TIMEOUT_SCAN_INTERVAL_MS:10000}
```

- Redis 不可用时 ShedLock 获取失败，扫描跳过本轮；应用仍可启动，其他接口不受影响。
- 扫描方法通过 `@Scheduled(scheduler = "focusTimeoutTaskScheduler")` 在专属单线程池执行，线程名前缀 `focus-timeout-`。
- `@SchedulerLock(name = "focus-timeout-scan", lockAtMostFor = 2m, lockAtLeastFor = 5s)` 保证多实例同一时刻只有一个扫描，且 5 秒内不重复扫描；数据库条件更新继续兜底幂等。
- 测试 profile 默认关闭定时扫描，由单元测试直接调用自动暂停服务。

## 9. 测试

| 测试 | 覆盖内容 |
| --- | --- |
| `FocusServiceTest` | 开始、旧会话替换、心跳、暂停、继续、终止、完成容差、任务缺失、终态幂等、活跃查询 |
| `FocusTimeoutServiceTest` | 20 秒阈值、paused 不扫描、终态/不存在跳过、置 paused 且不结算 |
| `FocusTimeoutScannerTest` | 逐会话处理、单条失败不影响其他、扫描异常不外抛 |
| `ScheduledTaskAnnotationsTest` | 超时扫描等定时任务必须绑定专属 scheduler 并配置唯一 ShedLock 锁 |
| `FocusApiWebMvcTest` | 七个接口状态码、JSON 字段、401/404/409/422、活跃查询空态/任务摘要、内部字段不返回 |
| `FocusApiIntegrationTest` | Testcontainers + MySQL：任务结算、暂停/继续、任务删除、用户隔离、自动暂停、活跃查询 |

集成测试默认跳过，设置 `RUN_INTEGRATION_TESTS=true` 后运行；测试只使用 Testcontainers 临时库。
