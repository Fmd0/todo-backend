# CLAUDE.md

> 本文件是 Claude Code 在本仓库工作时必须遵守的项目规范。所有代码生成、重构、审查行为都以此为准。**若本文件与用户当次指令冲突，以用户指令为准，但需先提示风险。**
>
> 2026-11-25 更新：用户模块实现中验证过的通用约定（直接响应、字符串错误码、UUID 主键、按需软删除、无状态 JWT、码点校验、严格 JSON 类型、`updatedAt` 按实际变化刷新）已固化到本规范。
>
> 2026-12-15 更新：引入 RBAC（`roles` / `user_roles`），访问令牌携带 `roles` claim，Controller 方法使用 `@RequireRole` 做方法级角色鉴权。

---

## 1. 项目定位

本仓库是一个基于 **Spring Boot 3 + MyBatis-Plus** 的模块化单体后端服务。

- 架构风格：**分层架构（Controller → Service → Mapper）**，按业务模块分包
- 部署形态：单机可运行，Docker 容器化，具备水平扩展能力
- 数据访问：**MyBatis-Plus 为主**，禁止混用 JPA

---

## 2. 技术栈（版本锁定，不得擅自升级或降级）

| 组件 | 版本 | 备注 |
|---|---|---|
| JDK | 17 (LTS) | 当前构建基线；升级到 21 须同步 pom、CI 与文档 |
| Spring Boot | 3.3.5 | 全部使用 `jakarta.*`，禁止 `javax.*` |
| Spring Security | 6.3.x | 使用 `SecurityFilterChain` Bean 配置，禁止 `WebSecurityConfigurerAdapter` |
| MyBatis-Plus | 3.5.9 | 使用 `mybatis-plus-spring-boot3-starter` |
| MySQL | 8.0+ | 字符集 `utf8mb4`，驱动 `com.mysql.cj.jdbc.Driver` |
| HikariCP | 5.x | 默认连接池 |
| Flyway | 10.x | 数据库版本管理，禁止手工改表 |
| Redis | 7.x | 缓存与 ShedLock 分布式锁；无状态 JWT 不依赖 Redis |
| ShedLock | 5.16.0 | 定时任务分布式互斥（Redis Provider） |
| Spring Kafka | 3.2.x | 专注奖励 outbox 发布与消费 |
| JJWT | 0.12.6 | |
| MapStruct | 1.6.3 | Entity ↔ DTO 转换 |
| Lombok | 1.18.x | |
| springdoc-openapi | 2.6.0 | Swagger UI |
| JUnit 5 / Mockito / AssertJ | 5.10 / 5.x / 3.26 | |
| Testcontainers | 1.20.4 | 集成测试 |
| Maven | 3.9.x | |

**版本红线**：Spring Boot 必须是 3.x（不是 2.x），所有 servlet/validation/persistence 相关 import 必须以 `jakarta.` 开头。

### 2.1 Maven 依赖下载与国内镜像

- 国内网络环境下载 Maven 依赖时，**优先配置国内镜像**，不要直接等待 Maven Central 慢速下载或反复中断。
- 推荐阿里云公共仓库 `https://maven.aliyun.com/repository/public`；示例见 [`docs/maven-settings.example.xml`](docs/maven-settings.example.xml)。
- 将 mirror 合并到 `~/.m2/settings.xml`，或在 IDEA 的 Maven 设置中指向该 settings 文件；私有仓库账号/密码不得提交到仓库。
- 当前环境可显式使用：`mvn -s docs/maven-settings.example.xml -Dmaven.repo.local=.m2/repository ...` 下载缺失依赖（不需要用户私有仓库凭据时）。
- **不要混用仓库来源做离线构建**：若 `.m2` 缓存原本由 Maven Central 填充，直接用 `mvn -o ...`；若通过镜像 settings 下载，后续 `-o` 也使用同一个 `-s`，否则可能报 `present, but unavailable`。
- 依赖已完整缓存时可使用离线构建：`mvn -o ...`；缺少依赖时先修镜像，**禁止**通过改版本号、删依赖或跳过测试绕过下载问题。
- 仓库内的 `.m2/` 仅是本地临时缓存，已加入 `.gitignore`，不得提交。
- 遇到构建卡住先判断是否为依赖下载：查看 Maven 输出/网络连接，确认后配置镜像重试；不要无脑重复杀进程。

---

## 3. 常用命令

```bash
# 编译
mvn -B clean compile

# 运行（本地开发，先准备 MySQL；Redis 按模块需要）
mvn spring-boot:run

# 单元测试 + WebMvc 测试（不启动容器）
mvn -B test

# 完整验证（单元 + WebMvc；Testcontainers 集成测试默认跳过）
mvn -B clean verify

# 含 Testcontainers 集成测试（需 Docker）
RUN_INTEGRATION_TESTS=true mvn -B clean verify

# 打包
mvn -B clean package -DskipTests

# 一键起依赖（MySQL + Redis）
docker compose up -d mysql redis

# 全量起服务
docker compose up -d
```

---

## 4. 项目结构（严格遵循）

```
com.example.<app>
├── <App>Application.java
├── common/
│   ├── api/          # PageResult 分页封装（成功响应不套 data）
│   ├── exception/    # BusinessException、ErrorCode、ErrorResponse、GlobalExceptionHandler
│   ├── config/       # MybatisPlusConfig、SecurityConfig、TimeConfig、OpenApiConfig
│   ├── jackson/      # 严格反序列化等 JSON 适配
│   ├── web/          # TraceIdFilter 等 Web 基础设施
│   ├── constant/     # 常量
│   └── util/         # 工具类（禁止放业务逻辑）
├── security/
│   ├── annotation/   # @RequireRole
│   ├── aspect/       # RequireRoleAspect（Spring AOP）
│   ├── jwt/          # JwtTokenProvider、JwtProperties
│   ├── filter/       # JwtAuthenticationFilter
│   ├── handler/      # 认证/鉴权失败处理器
│   └── role/         # RoleCode
├── module/
│   ├── user/
│   │   ├── controller/
│   │   ├── service/         # 接口 + impl 子包
│   │   ├── mapper/          # 继承 BaseMapper<T>
│   │   ├── entity/          # 与表一一对应
│   │   ├── dto/             # XxxRequest / XxxResponse / XxxQuery
│   │   ├── convert/         # MapStruct Mapper
│   │   └── ...              # 按需增加 constant/security/validation 等
│   └── ...（每个业务模块同构）
└── infrastructure/   # 外部适配：storage、cache、mq 等
```

**规则**：

- 新模块先建完整骨架：`controller/service/mapper/entity/dto/convert`；按需增加 `constant/security/validation` 等子包，不允许“先塞在别处”
- 跨模块调用只允许通过**对方 Service 接口**，禁止直接注入对方 Mapper
- `common` 与 `security` 不得依赖任何业务模块

---

## 5. 分层职责（硬性）

| 层 | 允许做 | 禁止做 |
|---|---|---|
| **Controller** | 接收参数、基础校验、调用 Service、返回响应 DTO/`ResponseEntity` | 业务逻辑、事务、直接调 Mapper、注入 `HttpServletRequest` 之外的容器对象 |
| **Service** | 业务校验、事务边界、领域逻辑、调用 Mapper | 感知 HTTP、返回 Entity 给上层 |
| **Mapper** | 继承 `BaseMapper<T>`，复杂 SQL 用 XML 或 `@Select` | 写业务判断 |
| **Entity** | 映射表结构，`@TableName`/`@TableId` | 出现在 Controller 出入参 |
| **DTO** | 请求/响应载体；简单约束可用 `jakarta.validation`，复杂规则由 Service 校验器负责 | 直接映射表结构 |

---

## 6. 统一规范（每个接口都必须遵守）

### 6.1 响应约定

- 成功响应直接返回资源对象、数组或分页对象，**不额外套 `data` 外壳**；HTTP 状态码表达结果，例如注册成功 `201`、登录成功 `200`。
- 所有非 2xx 响应统一使用：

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

- `code` 使用稳定的大写字符串（见 6.3），不得硬编码数字错误码。
- `message` 必须是可直接展示给用户的中文说明；`fields` 仅在字段级校验失败时出现，键为字段名，值为中文说明。
- 成功响应中的用户对象等资源不得包含密码、哈希、令牌或内部状态字段。
- 时间使用 ISO-8601 UTC（例如 `2026-11-25T01:00:00.000Z`），字段名使用 camelCase。
- `traceId` 写入 MDC、日志和响应头 `X-Trace-Id`，**不放入响应体**，避免破坏前端契约。
- 分页响应直接把 `PageResult<T>` 作为顶层对象返回，不额外套统一响应外壳。

### 6.2 分页参数

- `page` 从 **1** 开始，`size` 默认 20，**最大 100**（超出抛 400）
- 返回 `PageResult<T> { list, page, size, total, totalPages }`
- 分页对象直接作为成功响应顶层返回，不额外套统一响应外壳
- 底层用 MyBatis-Plus `Page<T>`

### 6.3 错误码

错误码是接口契约的一部分，使用稳定的 `UPPER_SNAKE_CASE` 字符串，定义在 `ErrorCode` 枚举中，**禁止在代码里硬编码字符串或数字**。

| code | HTTP | 使用场景 |
|---|---|---|
| `MALFORMED_REQUEST` | 400 | 请求体不是合法 JSON 对象，或 Content-Type 不受支持 |
| `INVALID_CREDENTIALS` | 401 | 登录凭证错误；不区分用户名不存在与密码错误 |
| `UNAUTHORIZED` | 401 | 令牌缺失、无效、过期、被篡改或对应用户不存在 |
| `FORBIDDEN` | 403 | 已登录但缺少 `@RequireRole` 要求的角色，或框架级无权限 |
| `NOT_FOUND` | 404 | 路径不存在（框架兜底） |
| `METHOD_NOT_ALLOWED` | 405 | HTTP 方法不支持（框架兜底） |
| `TASK_NOT_FOUND` | 404 | 任务不存在或不属于当前用户 |
| `MALL_ITEM_NOT_FOUND` | 404 | 商城礼品不存在或已被删除 |
| `USERNAME_TAKEN` | 409 | 用户名等唯一键冲突 |
| `INSUFFICIENT_POINTS` | 409 | 当前用户积分不足 |
| `FOCUS_SESSION_NOT_FOUND` | 404 | 专注会话不存在或不属于当前用户 |
| `FOCUS_SESSION_CONFLICT` | 409 | 开始专注时活跃指针冲突 |
| `TASK_ALREADY_COMPLETED` | 409 | 开始任务专注时任务已完成或剩余时长为 0 |
| `FOCUS_NOT_COMPLETE` | 409 | 完成专注时累计时长未达到容差 |
| `FOCUS_NOT_RUNNING` | 409 | 对非运行会话调用完成 |
| `LEADERBOARD_UNAVAILABLE` | 503 | 排行榜 Redis 不可用 |
| `VALIDATION_ERROR` | 422 | 必填缺失、类型错误、长度越界、取值非法 |
| `INTERNAL_ERROR` | 500 | 未预期异常 |

- 新模块新增错误码时，使用模块前缀或清晰语义（如 `TASK_NOT_FOUND`），不得复用含义不同的错误码。
- 登录失败必须返回相同的状态码、`code` 和 `message`，不得暴露账号是否存在。

### 6.4 异常处理

- 业务异常统一抛 `BusinessException(ErrorCode, msg, fields)`，`extends RuntimeException`；`fields` 可为空。
- `GlobalExceptionHandler` 用 `@RestControllerAdvice` 兜底，覆盖：
    - `BusinessException` → 对应 HTTP 状态、`code`、中文 message 与 fields
    - `MethodArgumentNotValidException` / `ConstraintViolationException` → 422，聚合字段错误
    - `HttpMessageNotReadableException` → 语法错误 400；字段类型错误 422（字段级）
    - `AccessDeniedException` → 403
    - `NoResourceFoundException` / 路径不存在 → 404
    - `HttpRequestMethodNotSupportedException` → 405
    - `Exception` → 500，日志记录 traceId 与堆栈，不泄露内部细节
- **禁止** `catch (Exception e) {}` 空捕获
- **禁止** 在 Controller 里 try-catch 业务异常
- 失败请求不得产生部分写入；唯一键等并发冲突由数据库约束兜底并转换为明确的业务错误

### 6.5 MyBatis-Plus 约定

- 实体主键默认 `String id` + `@TableId(type = IdType.INPUT)`，服务端生成 UUID v4；关联表或特殊表确需自增/雪花 ID 时，必须在模块文档中说明。
- 不强制软删除：默认不添加 `deleted` 字段；业务确需可恢复删除时再增加，并统一配置 `logic-delete-field=deleted`。
- 自动填充：`createdAt` 自动填充；`updatedAt` 由业务在字段实际变化时刷新，**禁止**用 `MetaObjectHandler` 对所有更新无条件刷新，登录/查询等操作不得刷新。
- 分页插件：`MybatisPlusInterceptor` + `PaginationInnerInterceptor(DbType.MYSQL)`，统一在 `MybatisPlusConfig` 注册。
- **禁止**在实体上使用 `@TableField(exist=false)` 承载业务数据；用 DTO 表达。
- 复杂 SQL 优先写 XML（`resources/mapper/*.xml`），**禁止字符串拼接 SQL**。
- 更新部分字段时优先使用 `LambdaUpdateWrapper` 只 set 实际变化的列，避免用 `updateById` 重写不可变字段。

### 6.6 参数校验

- 简单结构约束优先使用 `jakarta.validation`：`@NotBlank`、`@NotNull`、`@Size`、`@Email`、`@Min`、`@Pattern`。
- 码点长度、首尾空白、控制字符、跨字段规则、精确中文文案等复杂规则放 Service 的专用校验器（如 `UserFieldRules`），统一抛出 `BusinessException(ErrorCode.VALIDATION_ERROR, msg, fields)`。
- Controller 类上加 `@Validated`，DTO 入参在存在 Jakarta 注解时加 `@Valid`；不能因为 Service 已校验就省略基础类型约束。
- Unicode 可见长度按 `codePointCount` 计算，禁止用 `String.length()` 校验用户名、昵称、密码等长度。
- 字符串字段使用严格反序列化，禁止数字/布尔被 Jackson 静默转换成字符串；类型错误返回 422。

### 6.7 DTO 转换

- **必须**用 MapStruct（`@Mapper(componentModel = "spring")`）
- 禁止手写 5 行以上的 setter 堆叠
- 转换器统一放 `module/<x>/convert/`
- DTO 优先使用 `record`；需要区分“字段未出现”和“显式 null”时，使用带 presence 标记的 class 或专用 JSON 解析，不得用 `null` 同时表达两种语义

---

## 7. 编码规范

### 7.1 命名

| 类型 | 规范 | 示例 |
|---|---|---|
| 包 | 全小写 | `com.example.app.module.task` |
| 类 | UpperCamel | `TaskServiceImpl` |
| 方法/变量 | lowerCamel | `findByProjectId` |
| 常量 | UPPER_SNAKE | `MAX_PAGE_SIZE` |
| 表/字段 | snake_case | `project_member` |
| DTO | `XxxRequest` / `XxxResponse` / `XxxQuery` | `TaskCreateRequest` |
| 实体 | 无后缀 | `Task` |

### 7.2 代码风格

- 方法 ≤ 80 行，类 ≤ 500 行，超出必须拆分
- 魔法值必须定义为常量或枚举
- 时间统一 `java.time.*`，**禁止** `java.util.Date`、`Calendar`
- 金额使用 `BigDecimal`，禁止 `double`/`float`
- 使用 `Optional` 处理可空返回值，但**禁止**作为字段类型
- 字符串判空用 `StringUtils.hasText()` 或 `Objects.equals()`

### 7.3 日志

- 使用 Lombok `@Slf4j`，**禁止** `System.out` / `System.err` / `e.printStackTrace()`
- 级别：`error` 系统异常 / `warn` 业务异常 / `info` 关键流程 / `debug` 调试
- 必须带上下文参数：`log.info("create task, userId={}, projectId={}", userId, projectId)`
- 日志消息用英文，代码注释用中文
- 敏感字段（密码、令牌、手机号、身份证）**必须**脱敏
- **禁止**记录密码、密码哈希、访问令牌、请求体原文；令牌只允许出现在 `Authorization` 请求头中

### 7.4 事务

- `@Transactional` 只加在 Service 的 **public** 方法上
- 明确 `rollbackFor = Exception.class`
- 只读方法加 `@Transactional(readOnly = true)`
- **禁止**在事务中做远程调用、文件 IO、发 MQ
- 唯一索引、并发注册等场景必须以数据库约束兜底，不能只依赖“先查后写”；捕获唯一键冲突后转换为明确业务错误

### 7.5 注释

- 公共类、公共方法必须有 Javadoc（中文）
- 复杂逻辑必须注释「**为什么**」而非「做什么」
- 禁止 `// get id` 这类废话注释

---

## 8. 安全红线

- 密码必须 BCrypt（strength ≥ 10），**禁止**明文、MD5、可逆加密；如允许超过 72 字节的密码，先对 UTF-8 密码做 SHA-256 预哈希再 BCrypt，禁止截断。
- JWT 密钥从环境变量读取，**禁止**硬编码到任何文件；启动时校验长度不少于 32 字节。
- 所有非公开接口必须认证；RBAC 角色授权使用 `@RequireRole(RoleCode.XXX)` 标注在 Controller 方法上，由 `RequireRoleAspect` 通过 Spring AOP `@Around` 校验，禁止在 Controller 内手写角色判断。本期所有受保护方法使用 `@RequireRole(RoleCode.USER)`；未标注的非公开方法仅要求登录，新增受保护方法必须显式标注。
- 访问令牌通过 `roles` claim 携带角色编码；`JwtAuthenticationFilter` 将角色转换为 `ROLE_*` authorities。角色以令牌签发时为准，变更后需重新登录；缺少 `roles` claim 的令牌视为无效并返回 401。
- 令牌只通过 `Authorization: Bearer <token>` 传递，**不接受** Cookie、查询参数或请求体中的用户标识作为登录依据；令牌不得写入日志。
- 访问令牌默认有效期 7 天；服务端无状态，不保存会话，本期不提供刷新令牌、撤销或服务端登出。客户端退出登录删除本地令牌即可；如需“立即失效”，必须新增会话/撤销机制并同步文档。
- 登录失败不区分用户名不存在与密码错误，统一返回相同状态码、错误码和文案。
- 文件上传必须校验：扩展名白名单 + MIME + 文件头 + 大小（≤10MB），重命名存储。
- Redis 失败时降级为直接查库，不允许因缓存挂掉导致接口不可用。
- 数据库访问全部参数化，**禁止** `${}` 拼接用户输入。
- 生产环境 `spring.jpa.open-in-view=false`、`management.endpoints.web.exposure.include=health,info`。

---

## 9. 数据库规范

- 所有变更通过 **Flyway**，脚本放 `src/main/resources/db/migration/`
- 命名：`V{序号}__{描述}.sql`（如 `V1__init_schema.sql`）
- **禁止**修改已发布的迁移脚本
- 每张业务表必须包含：主键 `id`、`created_at`、`updated_at`；`deleted` 仅在业务需要可恢复删除时添加，不得为了统一而无条件添加。
- 主键默认 UUID v4 字符串（`CHAR(36)`/`VARCHAR(36)`，ASCII 排序规则）；如使用自增/雪花 ID，必须在模块文档中说明。
- 用户名等需要区分大小写的唯一列，使用 `utf8mb4_bin` 或 `utf8mb4_0900_as_cs` 排序规则；默认 `utf8mb4_0900_ai_ci` 是大小写不敏感的。
- 唯一性必须由数据库唯一索引兜底；应用层先查后写只用于友好提示，不能作为并发正确性的依据。
- 默认不建数据库外键，业务归属关系由应用层维护；确需数据库级强约束时再添加并说明。
- 索引命名：`idx_表_字段`、`uk_表_字段`
- 表与字段必须有 `COMMENT`
- 字符集统一 `utf8mb4`，引擎 InnoDB
- 时间列统一使用 `DATETIME(3)` 并以 UTC 存储
- 枚举/头像 ID 等有限取值使用 `CHECK` 约束兜底；长度约束同时使用应用层码点校验和数据库 `CHAR_LENGTH` 校验

---

## 10. 测试要求

- Service 层必须有单元测试（Mockito mock Mapper）
- Controller 关键路径用 `@WebMvcTest` 覆盖参数校验、异常映射、401/403 与错误结构
- 集成测试用 Testcontainers 起 MySQL，`@SpringBootTest` 全链路；无 Docker 环境下默认跳过，需通过 `RUN_INTEGRATION_TESTS=true` 显式开启
- Service 行覆盖率 ≥ 70%，核心业务分支覆盖率 ≥ 80%
- **必测场景**：登录成功/失败/凭证不区分、令牌缺失/过期/伪造/篡改、角色 claim 缺失、无角色访问 `@RequireRole` 返回 403、并发唯一键冲突、并发积分兑换不透支、专注状态流转/完成容差/心跳超时自动暂停、排行榜缓存/原子替换、专注奖励 outbox/Kafka 幂等、锁顺序、空 body、字段类型错误、分页越界、上传超限
- 测试之间相互独立，**禁止**顺序依赖

### 10.1 测试数据与数据库安全

- **禁止**在测试、联调、排障中执行 `DROP DATABASE`、`DROP TABLE`、`TRUNCATE`、无条件 `DELETE` / `UPDATE` 等删除或修改既有数据库、表、数据的操作。
- 只允许新增本次测试专属的数据；测试数据必须带可识别前缀和随机后缀（如 `it_` + UUID、`test_` + 时间戳），不得与既有数据重名。
- 测试结束后只按本次新增数据的主键/唯一键精确删除这些测试数据；**禁止**用清表、删库、删表作为清理手段。
- 优先使用 Testcontainers 或独立测试库/测试账号。使用共享本地 MySQL 时必须限定在独立测试库，并在操作前确认影响范围；Testcontainers 临时容器的整体销毁不受本限制。
- 如果测试确实需要修改既有数据，必须先备份或使用可回滚事务，测试结束恢复；默认不允许。

---

## 11. 交付与验收（DoD）

提交任何功能前自检：

- [ ] `mvn -B clean verify` 通过，无编译警告
- [ ] 新增接口有 Swagger 注解（`@Operation`、`@Schema`）
- [ ] 所有入参有校验：简单约束用 `jakarta.validation`，复杂规则在 Service 校验器；错误字段文案为中文
- [ ] 成功响应不额外套 `data`，错误响应符合 6.1 结构与 6.3 错误码
- [ ] 无硬编码密钥、无 `System.out`、无空 catch
- [ ] 涉及表的变更附带 Flyway 脚本，本地空库可一键初始化
- [ ] 测试只新增可识别的测试数据，未删除/修改既有数据；测试后仅精确清理本次新增数据
- [ ] Service 层有对应单测
- [ ] README 或 `docs/` 中对应的接口/表结构说明已更新

---

## 12. 与 Claude 协作的工作方式

### 12.1 生成代码时

1. **先给清单再给代码**：输出「本次将创建/修改的文件清单」，确认后再逐个文件输出完整内容
2. **禁止省略**：不允许用 `// ... 省略` 或 `...` 代替代码
3. **禁止一次性输出整项目**：按模块分阶段，每阶段自检后再继续
4. **优先复用**：`common`、`security` 中已有的能力必须复用，禁止重复造轮子
5. **生成完毕后**：生成一条git commit message，内容简洁，尽量控制在30字以内

### 12.2 遇到歧义时

- **先列出问题让用户确认**，不要自行假设
- 涉及以下内容时必须确认：表结构变更、接口路径变更、权限模型变更、引入新依赖

### 12.3 审查代码时

- 优先指出：**安全漏洞 > 事务/并发问题 > 分层违规 > 规范不符 > 风格问题**
- 每个问题给出：位置、原因、修复建议（可给代码片段）

### 12.4 禁止事项

- ❌ 引入 JPA / Hibernate
- ❌ 引入与 MyBatis-Plus 重复的 ORM 或 SQL 工具（如 JOOQ、MyBatis 原生 starter 并存）
- ❌ 使用 Spring Boot 2.x 的 API（`javax.*`、`WebSecurityConfigurerAdapter`）
- ❌ 引入未经确认的新依赖（Nacos、Consul、Kafka、Elasticsearch 等基础设施类）
- ❌ 在 `application.yml` 中提交真实密钥
- ❌ 擅自修改 `pom.xml` 中已锁定的版本号（升级/降级需先确认）
- ❌ 删除或跳过已有测试
- ❌ 生成与表结构不一致的实体字段

---

## 13. 当前业务模块

当前已实现：

| 模块 | 职责 | 关键实体 |
|---|---|---|
| user | 注册、登录、当前用户信息、资料更新、JWT 访问令牌、RBAC 角色 | `users` / `roles` / `user_roles` |
| task | 登录用户任务创建、按日期查询、全量更新、物理删除；按用户隔离 | `tasks` |
| mall | 商城概况、礼品兑换、兑换记录；积分以流水为事实来源 | `mall_items` / `point_transactions` / `redeemed_gifts` |
| focus | 专注会话开始、当前活跃会话查询、心跳、暂停、继续、终止、完成、心跳超时自动暂停 | `focus_sessions` / `user_active_focus` |
| leaderboard | 日榜/周榜只读查询、Redis 排名与资料缓存、日/周独立定时刷新 | Redis ZSet/Hash；不新增表 |
| focus-rewards | 个人周统计、连续天数、专注奖励 outbox、Kafka 消费、积分入账 | `focus_outbox` / `user_focus_daily` / `user_focus_streaks` |

任务接口必须从访问令牌解析 `users.id` 并按用户隔离数据，**禁止**接受请求体或查询参数中的 `userId`、`owner`。任务的 `completed`、`focusedSeconds` 由后续专注模块维护，任务接口只读；访客任务不进入任务后端，任务表不写入访客记录。

RBAC 采用 `users` / `roles` / `user_roles` 三表方案，本期只内置 `USER`（普通用户）角色，所有存量用户由 Flyway 回填、所有新注册用户在同一事务内关联该角色。不提供角色管理接口；角色变更后需重新登录刷新令牌。受保护 Controller 方法必须添加 `@RequireRole(RoleCode.USER)`，认证接口不添加。

积分商城不新增 `users.points` 或 `user_points` 余额表，积分余额、今日/本周获得均从 `point_transactions` 汇总；`point_transactions` 只追加。兑换和专注奖励等同一用户的积分写入必须串行化，兑换记录保存礼品快照。商城不提供管理员接口、礼品写接口或积分调整接口；礼品由管理员直接写 `mall_items`。

专注模块只通过 `TaskService` 更新任务的 `focused_seconds`、`completed`、`updated_at`，不通过任务 HTTP 接口写入；锁顺序固定为 `用户 → 会话 → 任务 → 活跃指针`。心跳超时扫描只把 `running` 会话自动置为 `paused`（保留活跃指针，不结算、不更新任务），定时任务使用 ShedLock 保证多实例调度互斥，数据库条件更新独立保证幂等。后续专注统计、排行榜等模块不放入 `users`、`tasks` 或 `mall_items` 表。

排行榜读接口只从 Redis 读取排名与昵称/头像，不访问数据库；日榜、周榜使用独立专属线程池和 ShedLock 刷新，先写临时 key 再用 Lua 原子替换正式 key。排行榜只新增 `focus_sessions(started_at, user_id)` 索引，不新增排行榜表。

专注奖励采用事务性 outbox：专注结算事务只写 `focus_outbox`，独立 `focusOutboxTaskScheduler` 发布到 Kafka，消费者按 `source_event_id` 幂等写入积分流水、`user_focus_daily`、`user_focus_streaks`。Kafka 不进入专注数据库事务；连续天数按 `Asia/Shanghai` 自然日和每日 120 秒达标计算。

**扩展预留**：消息推送、工作流引擎、多租户、ES 检索、报表导出——本期不实现，但设计时需预留接口（如 `Notifier`、`FileStorageService`）。

---

## 14. 附：核心公共类参考实现要求

以下类是全项目依赖的基石，实现质量直接决定整体质量：

- `ErrorResponse`：统一错误响应 `{"error":{"code","message","fields"}}`，`fields` 为空时省略
- `ErrorCode`：字符串错误码 + HTTP 状态 + 默认中文 message
- `BusinessException`：持有 `ErrorCode`、message 与字段级 `fields`
- `GlobalExceptionHandler`：`@RestControllerAdvice`，覆盖 6.4 中所有场景
- `PageResult<T>`：分页封装，`from(IPage<T>)` 转换方法，作为成功响应顶层返回
- `TraceIdFilter`：`OncePerRequestFilter`，traceId 写入 MDC 与 `X-Trace-Id` 响应头，不写响应体
- `MetaObjectHandler`：仅自动填充 `createdAt`；`updatedAt` 由业务按实际变化刷新
- `SecurityConfig`：无状态会话、两条 `permitAll` 路径规则（CORS 预检与公开路径）、其余 `anyRequest().authenticated()`；启用方法级安全；`@RequireRole` 由 `RequireRoleAspect` 通过 Spring AOP 校验
- `JwtTokenProvider`：HS256 签发/校验，`sub` 为用户 ID，`roles` claim 携带角色编码，默认 7 天有效期，令牌不写日志
- `PasswordHasher`：BCrypt（strength ≥ 10）+ 长密码 SHA-256 预哈希
- `StrictStringDeserializer`：拒绝数字/布尔被静默转成字符串

新增公共类前先确认 `common/` 下是否已有等价实现。
