# 用户模块后端实现说明

本文记录「用户」模块在当前仓库中的实现方式、接口契约、数据库结构与关键决策。需求边界以用户提供的《用户模块后端设计说明》为准。

## 1. 范围

已实现：

- 用户名 + 密码注册，注册成功即登录。
- 用户名 + 密码登录。
- 获取当前登录用户信息。
- 更新当前登录用户的昵称与头像。
- 访问令牌签发、携带与校验。
- RBAC 基础模型：角色表、用户角色关系表，内置普通用户角色 `USER`，方法级 `@RequireRole` 鉴权。

未实现：找回/修改密码、修改用户名、注销账号、邮箱/手机号、第三方登录、角色管理接口、多设备会话、令牌撤销、刷新令牌、服务端登出、头像上传、积分/兑换/统计/排行榜数据。访客不写入 `users` 表。

## 2. 接口

### 2.1 用户对象

四个接口共用同一个用户结构，字段始终返回：

```json
{
  "id": "7c9e6679-7425-40de-944b-e07fc1f90ae7",
  "username": "demo",
  "nickname": "小章鱼",
  "avatarId": "octopus",
  "createdAt": "2026-11-25T01:00:00.000Z",
  "updatedAt": "2026-11-25T01:10:00.000Z"
}
```

不返回密码、密码哈希、令牌、积分、兑换记录或专注统计。

### 2.2 注册

```http
POST /api/auth/register
Content-Type: application/json

{"username": "demo", "password": "123456"}
```

成功返回 `201`：

```json
{
  "accessToken": "eyJhbGciOiJIUzI1NiJ9...",
  "user": { "...": "用户对象" }
}
```

- 服务端生成 UUID v4 `id`、`createdAt`、`updatedAt`。
- 默认 `nickname = 小章鱼`、`avatarId = octopus`。
- 请求中的 `id`、`nickname`、`avatarId`、`createdAt`、`updatedAt` 一律忽略。
- 用户名并发冲突由数据库唯一索引兜底，只有一条记录能创建成功。

### 2.3 登录

```http
POST /api/auth/login
Content-Type: application/json

{"username": "demo", "password": "123456"}
```

成功返回 `200`，结构与注册相同。用户名去除首尾空白后精确匹配，区分大小写；密码按原样比对。用户名不存在与密码错误统一返回：

```json
{"error": {"code": "INVALID_CREDENTIALS", "message": "用户名或密码错误"}}
```

登录不修改用户记录，也不刷新 `updatedAt`；每次登录签发新令牌，旧令牌在有效期内继续有效。

### 2.4 获取当前用户

```http
GET /api/users/me
Authorization: Bearer <accessToken>
```

成功返回用户对象。未携带、无效、过期、被篡改或对应用户不存在的令牌统一返回 `401 UNAUTHORIZED`，文案「登录已失效，请重新登录」。

### 2.5 更新当前用户资料

```http
PATCH /api/users/me
Authorization: Bearer <accessToken>
Content-Type: application/json

{"nickname": "新昵称", "avatarId": "fox"}
```

- 至少提供一个字段；空 body、`{}` 或只包含不可修改字段时返回 `422`，文案「请至少修改一项资料」。
- 字段显式为 `null` 视为非法值。
- 只修改 `nickname` 与 `avatarId`；`username`、`password`、`id`、`createdAt`、`updatedAt` 被忽略。
- 两个字段都未实际变化时返回 `200`，`updatedAt` 不变；任一字段变化时刷新 `updatedAt`。
- 资料更新不会使已有令牌失效。

### 2.6 错误结构

```json
{
  "error": {
    "code": "VALIDATION_ERROR",
    "message": "用户名至少需要 2 个字符",
    "fields": {
      "username": "用户名至少需要 2 个字符"
    }
  }
}
```

`fields` 仅在字段级错误时出现。所有业务错误文案均为可直接展示的中文。

| HTTP | code | 使用场景 |
| --- | --- | --- |
| 400 | `MALFORMED_REQUEST` | 请求体不是合法 JSON 对象，或 Content-Type 不受支持 |
| 401 | `INVALID_CREDENTIALS` | 登录用户名不存在或密码错误 |
| 401 | `UNAUTHORIZED` | 令牌缺失、无效、过期、被篡改或用户不存在 |
| 403 | `FORBIDDEN` | 已登录用户缺少方法级 `@RequireRole` 要求的角色 |
| 404 | `NOT_FOUND` | 框架级路径不存在兜底 |
| 405 | `METHOD_NOT_ALLOWED` | 框架级 HTTP 方法不支持兜底 |
| 409 | `USERNAME_TAKEN` | 注册用户名已存在 |
| 422 | `VALIDATION_ERROR` | 必填缺失、类型错误、长度越界、取值非法 |
| 500 | `INTERNAL_ERROR` | 未预期异常 |

## 3. 字段规则

| 字段 | 规则 |
| --- | --- |
| `username` | 去除首尾空白后 2–32 个字符；不含空白或控制字符；全局唯一；区分大小写；不可修改 |
| `password` | 6–64 个字符；不得全为空白；不含控制字符；按原样处理，不去除首尾空白 |
| `nickname` | 去除首尾空白后 1–16 个字符；不含控制字符；允许重复；默认为「小章鱼」 |
| `avatarId` | 只能是 `octopus`、`fox`、`whale`、`cat`、`rabbit`、`sunflower`、`penguin`、`moon` 之一；默认 `octopus` |

登录只校验用户名、密码非空，不套用注册长度与字符规则，避免通过校验差异推断账号信息。

## 4. 数据库

迁移脚本：[`V1__create_users.sql`](../src/main/resources/db/migration/V1__create_users.sql)

`users` 表字段：

| 列 | 类型 | 说明 |
| --- | --- | --- |
| `id` | `CHAR(36)` ASCII | UUID v4 主键 |
| `username` | `VARCHAR(32)` `utf8mb4_bin` | 唯一索引 `uk_users_username`；区分大小写 |
| `password_hash` | `VARCHAR(100)` ASCII | BCrypt 哈希 |
| `nickname` | `VARCHAR(16)` | 默认「小章鱼」，非唯一 |
| `avatar_id` | `VARCHAR(16)` ASCII | 默认 `octopus`，CHECK 限制 8 个值 |
| `created_at` | `DATETIME(3)` | UTC，创建后不变 |
| `updated_at` | `DATETIME(3)` | UTC，仅在资料实际变化时刷新 |

数据库层还包含 `username`/`nickname` 长度 CHECK、`password_hash <> ''` CHECK、`avatar_id` 取值 CHECK。表使用 InnoDB、`utf8mb4`，不建外键，不建软删除字段。

`username` 使用 `utf8mb4_bin` 是为了让 `Demo` 与 `demo` 成为两个不同账号；普通 `utf8mb4_0900_ai_ci` 会让唯一索引和查询变成大小写不敏感。

### 4.1 角色与用户角色关系

迁移脚本：[`V9__create_role_tables.sql`](../src/main/resources/db/migration/V9__create_role_tables.sql)

`roles` 表字段：

| 列 | 类型 | 说明 |
| --- | --- | --- |
| `id` | `CHAR(36)` ASCII | UUID v4 主键；内置普通用户角色使用固定 ID |
| `code` | `VARCHAR(32)` ASCII | 角色编码，唯一索引 `uk_roles_code`；本期为 `USER` |
| `name` | `VARCHAR(64)` | 角色名称，本期为「普通用户」 |
| `created_at` | `DATETIME(3)` | UTC |
| `updated_at` | `DATETIME(3)` | UTC |

`user_roles` 表字段：

| 列 | 类型 | 说明 |
| --- | --- | --- |
| `id` | `CHAR(36)` ASCII | UUID v4 主键 |
| `user_id` | `CHAR(36)` ASCII | 关联 `users.id` |
| `role_id` | `CHAR(36)` ASCII | 关联 `roles.id` |
| `created_at` | `DATETIME(3)` | UTC |
| `updated_at` | `DATETIME(3)` | UTC |

- 唯一索引 `uk_user_roles_user_role (user_id, role_id)`，索引 `idx_user_roles_role_id`。
- `user_id`、`role_id` 通过外键指向 `users`、`roles`，`ON DELETE RESTRICT`。
- 迁移脚本插入 `USER` 角色，并把迁移前已存在的全部用户批量关联到该角色。
- 新用户注册时，在创建用户记录的同一事务内写入 `user_roles`；角色写入失败会使注册整体回滚。

## 5. 安全设计

- 密码使用 BCrypt（strength 12）存储，绝不存明文。
- 由于 BCrypt 只处理前 72 字节，而接口允许 64 个字符，实现先对 UTF-8 密码做 SHA-256，再把固定长度的十六进制摘要交给 BCrypt。这样长密码不会被静默截断，数据库中仍然是不可逆 BCrypt 哈希。
- 令牌使用 HS256 JWT，`sub` 为用户 ID，有效期 7 天。客户端只把令牌当作不透明字符串保存和回传，不解析内容。
- 令牌额外包含 `roles` claim（角色编码数组）；登录与注册时查询用户角色并写入令牌。升级前签发且没有 `roles` claim 的旧令牌按无效令牌处理，返回 401，需要重新登录。
- `JwtAuthenticationFilter` 校验令牌后，把 `roles` claim 转换为 `ROLE_*` authorities 写入 `SecurityContext`；角色表是令牌签发时的角色事实来源。服务端不按请求查库刷新角色，角色变更要重新登录或等令牌过期后才能生效。
- RBAC 使用 `roles`、`user_roles` 两张新增表，与既有 `users` 构成三表方案。本期所有用户都是普通用户 `USER`；`roles` 的 `code` 与 `RoleCode` 枚举保持一致。
- 受保护 Controller 方法使用 `@RequireRole(RoleCode.USER)`，该注解只允许标注在方法上。`RequireRoleAspect` 通过 Spring AOP 的 `@Aspect` / `@Around` 在方法执行前校验角色，角色不匹配统一返回 `403 FORBIDDEN`，文案「没有访问权限」。
- 角色切面依赖 `aspectjweaver`（版本由 Spring Boot 管理）；WebMvc 切片测试通过测试配置启用 AOP 并导入切面。
- 未标注 `@RequireRole` 的非公开方法仍只要求登录通过；`anyRequest().authenticated()` 负责兜底认证。新增受保护方法必须显式添加角色注解。
- `SecurityConfig` 只保留两组 `permitAll` 路径规则（CORS 预检 `OPTIONS /**`、公开路径 `/api/auth/**` 与接口文档/错误页），其余请求全部要求认证。
- 服务端无会话，不提供刷新令牌或撤销接口；登出由客户端删除本地令牌完成。令牌在过期前保持有效。
- `JWT_SECRET` 从环境变量读取，启动时校验长度不少于 32 字节；代码和配置文件中没有默认生产密钥。本地开发可使用项目根目录的 `.env`（Spring `optional:file:.env[.properties]` 导入），生产环境必须使用部署平台注入的环境变量。
- 登录失败不区分用户名不存在与密码错误；用户不存在时也会执行一次占位 BCrypt 比对，降低通过响应时间枚举账号的风险。
- 令牌只从 `Authorization: Bearer` 读取，不接受 Cookie、查询参数或请求体中的用户标识；令牌不写入日志。
- 错误响应不包含密码、哈希、令牌或堆栈；未预期异常只记录服务端日志和 traceId。

## 6. 关键实现决策（已回写 CLAUDE.md）

本模块中具有通用性的决策已经回写到 `CLAUDE.md`，后续模块直接遵循，不再作为用户模块的例外：

| 主题 | 当前项目规范 |
| --- | --- |
| Spring Boot | 3.3.5（初始骨架为 4.0.10，已调整） |
| JDK | 17 LTS |
| 主键 | 默认 UUID v4 字符串 + `IdType.INPUT` |
| 软删除 | 不强制；默认不加 `deleted`，业务需要可恢复删除时再加 |
| 成功响应 | 直接返回资源对象/`PageResult`，不套 `data` |
| 错误码 | 稳定字符串错误码 + 中文 `message` + 字段级 `fields` |
| 令牌 | 无状态 JWT，7 天；不刷新、不撤销、无服务端登出 |
| 密码 | BCrypt（strength 12）；超过 72 字节先做 SHA-256 预哈希 |
| 数据库 | `id`/`created_at`/`updated_at` 必填；默认无外键；`deleted` 按需 |
| 参数校验 | DTO 字段只使用 `jakarta.validation` 标准注解（`@NotBlank`、`@Size`、`@Pattern`、`@Min`/`@Max` 等）；不新增自定义校验注解，无法表达的规则不校验 |
| `updatedAt` | 仅在昵称/头像等字段实际变化时刷新，登录/查询不刷新 |

`users` 表仍严格按本文第 4 节，只包含需求定义的 7 列；这是本模块的业务表边界，不是通用规范的一部分。

其余方面遵循项目分层：Controller → Service → Mapper，Entity 不出现在 Controller，DTO 与 Entity 通过 MapStruct 转换，Flyway 管理表结构，时间统一使用 `java.time.*`。

## 7. 代码结构

```text
org.example.todobackend
├── common
│   ├── config        # Security、MyBatis-Plus、时间源、OpenAPI
│   ├── exception     # ErrorCode、BusinessException、统一响应、全局异常处理
│   ├── jackson       # 严格字符串/去空白反序列化
│   └── web           # TraceIdFilter
├── security
│   ├── annotation    # RequireRole 方法级角色注解
│   ├── aspect        # RequireRoleAspect（Spring AOP）
│   ├── filter        # JwtAuthenticationFilter
│   ├── handler       # 401/403 JSON 处理器
│   ├── jwt           # JwtTokenProvider、JwtProperties、JwtPrincipal
│   └── role          # RoleCode
└── module.user
    ├── constant
    ├── controller
    ├── convert
    ├── dto
    ├── entity        # User、Role、UserRole
    ├── mapper        # UserMapper、RoleMapper、UserRoleMapper
    ├── security      # PasswordHasher
    └── service       # UserService、UserRoleService
```

## 8. 测试

| 测试 | 覆盖内容 |
| --- | --- |
| `UserValidationTest` | 用户名/密码/昵称/头像的标准注解长度、空白、控制字符规则 |
| `PasswordHasherTest` | 哈希不可逆、随机盐、超过 BCrypt 72 字节的长密码 |
| `JwtTokenProviderTest` | 签发/解析、`roles` claim、缺少角色声明的旧令牌、7 天有效期、过期、篡改、错误密钥、非法配置 |
| `UserRoleServiceImplTest` | 注册时写入 `USER` 角色、默认角色缺失、查询用户角色 |
| `UserServiceImplTest` | 注册默认值与角色写入、重复用户名、登录失败一致性、角色为空的登录、资料更新、`updatedAt` 规则、忽略字段 |
| `UserApiWebMvcTest` | HTTP 状态码、JSON 结构、401、403 无角色、400、422、409、类型错误、注解校验、空 body |
| `UserApiIntegrationTest` | Testcontainers + MySQL 全链路，默认跳过，设置 `RUN_INTEGRATION_TESTS=true` 后运行 |

> 测试数据遵循 `CLAUDE.md` 10.1：禁止删库、删表、清表或删除/修改既有数据；只新增带唯一前缀的测试数据，测试后按主键精确清理本次新增数据。集成测试优先使用 Testcontainers 临时库，不连接共享 MySQL。

## 9. 前端对接要点

- 登录/注册响应中的 `accessToken` 保存到本地；后续请求加 `Authorization: Bearer <token>`。
- 前端 `ProfileStore.name` 对应 `nickname`，`ProfileStore.avatarId` 对应 `avatarId`。
- 应用启动时若有本地令牌，调用 `GET /api/users/me` 恢复会话；返回 401 时清除本地登录态。
- 退出登录不调用后端，删除本地令牌和用户信息、停止专注、清空查询缓存即可。
- 头像 emoji、底色和样式由前端根据 `avatarId` 映射，后端只返回 ID。
- 访客任务数据不迁移；登录/注册成功后由前端丢弃访客数据。
