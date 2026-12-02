# 任务模块后端实现说明

本文记录「任务」模块在当前仓库中的实现方式、接口契约、数据库结构与关键决策。需求边界以任务模块设计说明为准；用户、令牌与 `users` 表见 [用户模块文档](user-module.md)。

## 1. 范围

已实现：

- 登录用户任务创建。
- 按日期查询当前用户任务。
- 全量更新当前用户任务的可编辑字段。
- 物理删除当前用户任务。
- 任务归属用户隔离。
- `completed`、`focusedSeconds` 的读取（由后续专注模块维护，任务接口只读）。

未实现：访客任务后端、重复任务、跨日期复制、任务分享/转移、手动完成、专注接口、子任务、标签、优先级、附件、排序、搜索、分页、软删除、回收站、提醒、统计、积分、商城等。

## 2. 接口

| 方法 | 路径 | 用途 | 认证 | 成功状态 |
| --- | --- | --- | --- | --- |
| `GET` | `/api/tasks?date=YYYY-MM-DD` | 查询当前用户某一天全部任务 | 是 | `200` |
| `POST` | `/api/tasks` | 新增当前用户任务 | 是 | `201` |
| `PUT` | `/api/tasks/{id}` | 全量更新当前用户任务 | 是 | `200` |
| `DELETE` | `/api/tasks/{id}` | 物理删除当前用户任务 | 是 | `204` |

所有接口使用 `Authorization: Bearer <accessToken>`。当前用户只由令牌确定，不接受请求体、查询参数或路径中的 `userId`、`user_id`、`owner`。

### 2.1 任务对象

```json
{
  "id": "5f0c2a7e-8b1d-4c3e-9a2f-0d6b7c8e9f10",
  "title": "写周报",
  "durationMinutes": 30,
  "timeType": "afternoon",
  "date": "2026-11-25",
  "emoji": "📝",
  "iconTone": "afternoon",
  "notes": "先整理数据",
  "completed": false,
  "focusedSeconds": 600,
  "createdAt": "2026-11-25T01:00:00.000Z",
  "updatedAt": "2026-11-25T01:10:00.000Z"
}
```

- `emoji`、`notes` 无值时省略，不返回 `null`；`iconTone` 始终返回，默认 `neutral`。
- `completed`、`focusedSeconds` 始终返回；任务接口不提供写入口。
- 不返回 `user_id`、`userId` 或任何归属标识。
- 响应直接返回任务对象或数组，不额外套 `data`。

### 2.2 查询

`GET /api/tasks?date=2026-11-25`

- `date` 必填，格式 `YYYY-MM-DD`；缺失或非法返回 `422 VALIDATION_ERROR`。
- 只返回当前用户、该字面日期的任务，包含已完成任务。
- 排序：`createdAt` 升序，再按 `id` 升序。
- 无任务返回 `200 []`。

### 2.3 新增

`POST /api/tasks`

必填：`title`、`durationMinutes`、`timeType`、`date`。
可选：`emoji`、`iconTone`、`notes`。

- 服务端生成 `id`、`createdAt`、`updatedAt`，写入当前令牌用户 `user_id`。
- `completed = false`、`focusedSeconds = 0`、`iconTone` 缺省为 `neutral`。
- 请求中的 `id`、`userId`、`user_id`、`owner`、`completed`、`focusedSeconds`、`createdAt`、`updatedAt` 一律忽略。
- 不校验标题唯一性，不创建重复规则或访客任务。

### 2.4 全量更新

`PUT /api/tasks/{id}`

请求是「可编辑字段的完整快照」：

- 必须包含 `title`、`durationMinutes`、`timeType`、`date`。
- `emoji`、`iconTone`、`notes` 可省略；省略、`null`、空串均表示清空。
- `emoji`、`notes` 清空后落库为 `NULL`，响应省略；`iconTone` 清空后按 `neutral`。
- 只修改可编辑字段，`user_id`、`completed`、`focusedSeconds`、`createdAt` 不变。
- 每次成功 PUT 都刷新 `updatedAt`；即使同一毫秒内连续更新也保证前进。
- 任务不存在或不属于当前用户，统一返回 `404 TASK_NOT_FOUND`。

### 2.5 删除

`DELETE /api/tasks/{id}`

- 物理删除，成功 `204`，无响应体。
- 任务存在活跃专注会话（`running`/`paused`）时禁止删除，返回 `409 TASK_IN_ACTIVE_FOCUS`。
- 删除不存在或不属于当前用户的任务返回 `404 TASK_NOT_FOUND`；重复删除返回 404。
- 不级联删除其他数据；任务进入终态会话后允许删除，历史会话保留。

### 2.6 错误响应

统一结构：

```json
{
  "error": {
    "code": "TASK_NOT_FOUND",
    "message": "任务不存在"
  }
}
```

| HTTP | code | 场景 |
| --- | --- | --- |
| 400 | `MALFORMED_REQUEST` | 请求体不是合法 JSON 对象或格式不可解析 |
| 401 | `UNAUTHORIZED` | 令牌缺失、无效、过期或对应用户不存在 |
| 404 | `TASK_NOT_FOUND` | 任务不存在或不属于当前用户 |
| 409 | `TASK_IN_ACTIVE_FOCUS` | 任务存在运行中或暂停中的专注会话，禁止删除 |
| 422 | `VALIDATION_ERROR` | 必填缺失、类型错误、枚举非法、日期非法、长度越界 |
| 500 | `INTERNAL_ERROR` | 未预期异常 |

## 3. 字段规则

| 字段 | 规则 |
| --- | --- |
| `title` | 去除首尾空白后 1–200 个字符 |
| `durationMinutes` | 1–5999 的整数；拒绝字符串、小数、布尔 |
| `timeType` | `anytime` / `morning` / `afternoon` / `evening` |
| `date` | 合法 `YYYY-MM-DD` 日历日，按字面值存取，不做时区换算 |
| `emoji` | 可选，最多 32 个字符；空串视为清空 |
| `iconTone` | `morning` / `afternoon` / `evening` / `anytime` / `neutral`；缺省、null、空串按 `neutral` |
| `notes` | 可选，最多 2000 个字符；去除首尾空白，空串视为清空 |

## 4. 数据库

迁移脚本：[`V2__create_tasks.sql`](../src/main/resources/db/migration/V2__create_tasks.sql)

`tasks` 表：

| 列 | 类型 | 说明 |
| --- | --- | --- |
| `id` | `CHAR(36)` ASCII | UUID v4 主键 |
| `user_id` | `CHAR(36)` ASCII | 外键 `users.id`，不可变 |
| `title` | `VARCHAR(200)` | 任务标题 |
| `duration_minutes` | `INT` | 计划专注分钟数 |
| `time_type` | `VARCHAR(16)` ASCII | 时间段枚举 |
| `task_date` | `DATE` | 归属日历日 |
| `emoji` | `VARCHAR(32)` | 可选图标 |
| `icon_tone` | `VARCHAR(16)` ASCII | 默认 `neutral` |
| `notes` | `VARCHAR(2000)` | 可选备注 |
| `completed` | `TINYINT(1)` | 默认 0，由专注模块维护 |
| `focused_seconds` | `BIGINT` | 默认 0，由专注模块维护 |
| `created_at` | `DATETIME(3)` | UTC |
| `updated_at` | `DATETIME(3)` | UTC |

索引与约束：

- 主键 `id`。
- 外键 `fk_tasks_user_id` 引用 `users.id`，`ON DELETE RESTRICT`。
- 复合索引 `idx_tasks_user_date_created (user_id, task_date, created_at, id)`。
- CHECK：时间段、图标背景、时长范围、专注秒数非负、标题/emoji/notes 长度。
- 不建标题唯一索引；不建软删除字段。

## 5. 用户隔离与专注字段

- 每个任务操作先调用用户模块 `UserService.getCurrentUser(userId)`，令牌对应用户不存在时返回 401。
- 查询、更新、删除都带 `user_id = 当前用户` 条件；跨用户访问按任务不存在返回 404，不返回 403。
- 创建时 `user_id` 取当前令牌用户，客户端无法指定或修改。
- `completed`、`focusedSeconds` 由专注模块维护；任务接口创建时初始化为 `false`/`0`，查询原样返回，更新时忽略客户端传入值。

## 6. 实现结构

```text
org.example.todobackend
├── common
│   ├── exception     # ErrorCode 增加 TASK_NOT_FOUND / TASK_IN_ACTIVE_FOCUS
│   ├── jackson       # 严格字符串/整数/去空白反序列化
│   └── config        # MapperScan 增加 task.mapper
└── module.task
    ├── constant      # TaskConstants
    ├── controller    # TaskController
    ├── convert       # TaskConverter
    ├── dto           # TaskSaveRequest / TaskResponse，字段约束直接标注在请求 DTO 上
    ├── entity        # Task
    ├── mapper        # TaskMapper
    └── service       # TaskService + impl
```

## 7. 测试

| 测试 | 覆盖内容 |
| --- | --- |
| `TaskValidationTest` | 标题、时长、时间段、日期、emoji、iconTone、notes 的标准注解边界 |
| `TaskServiceImplTest` | 创建默认值、全量更新、清空可选字段、专注字段保持、404、用户校验、活跃专注禁止删除 |
| `TaskApiWebMvcTest` | HTTP 状态码、JSON 结构、可选字段省略、401/404/409/422、注解校验、严格整数类型 |
| `TaskApiIntegrationTest` | Testcontainers + MySQL 全链路：创建、查询、排序、隔离、更新、删除、数据库约束 |

集成测试默认跳过，设置 `RUN_INTEGRATION_TESTS=true` 后运行；测试只使用 Testcontainers 临时数据库，不连接共享 MySQL。

## 8. 测试数据规范

遵循 `CLAUDE.md` 10.1：禁止删库、删表、清表或删除/修改既有数据；只新增带 `it_` 前缀和随机后缀的测试数据，测试结束后按主键精确清理本次新增数据。前端/联调如使用共享本地 MySQL，必须只操作自己新增的任务与用户数据。
