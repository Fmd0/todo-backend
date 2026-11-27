# 专注模式后端实现说明

本文记录「专注模式」模块的接口、状态机、结算规则、锁顺序与超时扫描实现。用户与令牌见 [用户模块文档](user-module.md)，任务实体见 [任务模块文档](task-module.md)。

## 1. 接口

所有接口都需要 `Authorization: Bearer <accessToken>`，当前用户只由令牌确定。

| 方法 | 路径 | 成功状态 |
| --- | --- | --- |
| `POST` | `/api/focus-sessions/start` | 201 |
| `POST` | `/api/focus-sessions/{id}/heartbeat` | 200 |
| `POST` | `/api/focus-sessions/{id}/pause` | 200 |
| `POST` | `/api/focus-sessions/{id}/resume` | 200 |
| `POST` | `/api/focus-sessions/{id}/terminate` | 200 |
| `POST` | `/api/focus-sessions/{id}/complete` | 200 |

不提供查询活跃会话、历史列表、恢复、管理员接口。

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

## 2. 状态与结算

状态：`running`、`paused`、`completed`、`terminated`、`timeout`。

结束原因：`normal`、`user_terminated`、`new_session`、`task_deleted`、`heartbeat_timeout`。

- 所有结算使用服务端时间；一次请求只取一次，响应返回 `serverTime`。
- 运行段结算：`delta = min(max(0, floor((now-lastResumeAt)/1s)), planned-accumulated)`；`lastResumeAt += delta`，`lastHeartbeatAt = now`。
- 不足 1 秒的余量在心跳时保留；暂停、终止、完成时不再累计。
- 达到计划时长：心跳/暂停返回 `completed`/`normal`；终止仍按 `user_terminated` 结束。
- 完成容差：`max(1, plannedSeconds - 2)`；不足返回 `409 FOCUS_NOT_COMPLETE`，不写会话、任务或指针。
- `paused` 调用完成返回 `409 FOCUS_NOT_RUNNING`；任务缺失优先，按 `task_deleted` 终止。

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
- 超时扫描：锁会话 → 删除指针；不锁用户、不锁任务。
- 删除指针必须使用 `user_id + session_id` 条件。
- 同一用户 `start` 由用户行锁串行化；指针唯一约束作为兜底，冲突返回 `409 FOCUS_SESSION_CONFLICT`。
- 终态操作幂等：返回当前状态，不重复结算或更新任务。

## 5. 心跳超时扫描

- 每 10 秒扫描一次；条件为 `status = running AND last_heartbeat_at < now - 20s`。
- `paused` 不参与扫描。
- 每条会话独立事务：锁定会话、重新校验阈值、置 `timeout`、`end_reason = heartbeat_timeout`、`ended_at = now`、删除指针。
- 不结算、不更新任务、不写积分。
- 扫描使用 Redis 固定锁 `focus:timeout:scan`，TTL 60 秒，持有者 token 校验释放；Redis 不可用时跳过本轮。
- 数据库条件更新保证即使锁过期/重复扫描也只产生终态。

## 6. 数据库

迁移：[`V5__create_focus_tables.sql`](../src/main/resources/db/migration/V5__create_focus_tables.sql)

`focus_sessions`：

- `id`、`user_id`（FK users）、`task_id`（逻辑引用 tasks，不建 FK）、`status`、`planned_seconds`、`accumulated_seconds`、`started_at`、`last_resume_at`、`last_heartbeat_at`、`pause_started_at`、`ended_at`、`end_reason`。
- 索引 `(user_id, status)`、`(status, last_heartbeat_at)`、`task_id`。
- CHECK：状态、结束原因、计划/累计范围、活跃/终态字段一致性、暂停字段一致性。

`user_active_focus`：

- `user_id` 主键（一个用户最多一个活跃会话）、`session_id` 唯一（FK focus_sessions）、`updated_at`。

## 7. 关键文件

- [FocusController.java](../src/main/java/org/example/todobackend/module/focus/controller/FocusController.java)
- [FocusServiceImpl.java](../src/main/java/org/example/todobackend/module/focus/service/impl/FocusServiceImpl.java)
- [FocusTimeoutScanner.java](../src/main/java/org/example/todobackend/module/focus/scheduler/FocusTimeoutScanner.java)
- [FocusTimeoutServiceImpl.java](../src/main/java/org/example/todobackend/module/focus/service/impl/FocusTimeoutServiceImpl.java)
- [FocusRedisLock.java](../src/main/java/org/example/todobackend/module/focus/redis/FocusRedisLock.java)
- [TaskService.java](../src/main/java/org/example/todobackend/module/task/service/TaskService.java)（`settleFocus`/`findFocusTask`）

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

- 未配置 Redis 时应用仍可启动；扫描获取锁失败会跳过本轮，其他接口不受影响。
- 测试 profile 默认关闭定时扫描，由单元测试直接调用超时服务。

## 9. 测试

| 测试 | 覆盖内容 |
| --- | --- |
| `FocusServiceTest` | 开始、旧会话替换、心跳、暂停、继续、终止、完成容差、任务缺失、终态幂等 |
| `FocusTimeoutServiceTest` | 20 秒阈值、paused 不超时、终态/不存在跳过、指针删除 |
| `FocusTimeoutScannerTest` | Redis 锁未获取跳过、逐会话处理、单条失败不影响其他、释放锁 |
| `FocusApiWebMvcTest` | 六个接口状态码、JSON 字段、401/404/409/422、内部字段不返回 |
| `FocusApiIntegrationTest` | Testcontainers + MySQL：任务结算、暂停/继续、任务删除、用户隔离、超时服务 |

集成测试默认跳过，设置 `RUN_INTEGRATION_TESTS=true` 后运行；测试只使用 Testcontainers 临时库。
