# CLAUDE.md

> 本文件是 Claude Code 在本仓库工作时必须遵守的项目规范。所有代码生成、重构、审查行为都以此为准。**若本文件与用户当次指令冲突，以用户指令为准，但需先提示风险。**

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
| JDK | 21 (LTS) | 使用虚拟线程 |
| Spring Boot | 3.3.x | 全部使用 `jakarta.*`，禁止 `javax.*` |
| Spring Security | 6.3.x | 使用 `SecurityFilterChain` Bean 配置，禁止 `WebSecurityConfigurerAdapter` |
| MyBatis-Plus | 3.5.7+ | 使用 `mybatis-plus-spring-boot3-starter` |
| MySQL | 8.0+ | 字符集 `utf8mb4`，驱动 `com.mysql.cj.jdbc.Driver` |
| HikariCP | 5.x | 默认连接池 |
| Flyway | 10.x | 数据库版本管理，禁止手工改表 |
| Redis | 7.x | 缓存 + 令牌黑名单 + 限流 |
| JJWT | 0.12.x | |
| MapStruct | 1.6.x | Entity ↔ DTO 转换 |
| Lombok | 1.18.x | |
| springdoc-openapi | 2.6.x | Swagger UI |
| JUnit 5 / Mockito / AssertJ | 5.10 / 5.x / 3.26 | |
| Testcontainers | 1.20.x | 集成测试 |
| Maven | 3.9.x | |

**版本红线**：Spring Boot 必须是 3.x（不是 2.x），所有 servlet/validation/persistence 相关 import 必须以 `jakarta.` 开头。

---

## 3. 常用命令

```bash
# 编译
mvn -B clean compile

# 运行（本地开发，需先启动 MySQL + Redis）
mvn spring-boot:run -Dspring-boot.run.profiles=dev

# 单元测试（不启动容器）
mvn -B test

# 完整验证（含集成测试）
mvn -B clean verify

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
│   ├── api/          # R<T> 统一响应、PageResult 分页封装
│   ├── exception/    # BusinessException、ErrorCode 枚举、GlobalExceptionHandler
│   ├── config/       # MybatisPlusConfig、SecurityConfig、RedisConfig、WebConfig
│   ├── constant/     # 常量
│   └── util/         # 工具类（禁止放业务逻辑）
├── security/
│   ├── jwt/          # JwtTokenProvider、JwtProperties
│   ├── filter/       # JwtAuthenticationFilter
│   └── handler/      # 认证/鉴权失败处理器
├── module/
│   ├── user/
│   │   ├── controller/
│   │   ├── service/         # 接口 + impl 子包
│   │   ├── mapper/          # 继承 BaseMapper<T>
│   │   ├── entity/          # 与表一一对应
│   │   ├── dto/             # XxxRequest / XxxResponse / XxxQuery
│   │   └── convert/         # MapStruct Mapper
│   └── ...（每个业务模块同构）
└── infrastructure/   # 外部适配：storage、cache、mq 等
```

**规则**：

- 新模块必须先建完整 7 个子包骨架，不允许"先塞在别处"
- 跨模块调用只允许通过**对方 Service 接口**，禁止直接注入对方 Mapper
- `common` 与 `security` 不得依赖任何业务模块

---

## 5. 分层职责（硬性）

| 层 | 允许做 | 禁止做 |
|---|---|---|
| **Controller** | 接收参数、`@Valid` 校验、调用 Service、组装 `R<T>` 返回 | 业务逻辑、事务、直接调 Mapper、注入 `HttpServletRequest` 之外的容器对象 |
| **Service** | 业务校验、事务边界、领域逻辑、调用 Mapper | 感知 HTTP、返回 Entity 给上层 |
| **Mapper** | 继承 `BaseMapper<T>`，复杂 SQL 用 XML 或 `@Select` | 写业务判断 |
| **Entity** | 映射表结构，`@TableName`/`@TableId` | 出现在 Controller 出入参 |
| **DTO** | 请求/响应载体，带 `jakarta.validation` 注解 | 直接映射表结构 |

---

## 6. 统一规范（每个接口都必须遵守）

### 6.1 统一响应

所有 Controller 方法返回 `R<T>` 或 `R<PageResult<T>>`：

```java
public record R<T>(int code, String message, T data, String traceId, Instant timestamp) {
    public static <T> R<T> ok(T data) { ... }
    public static <T> R<T> fail(ErrorCode ec, String msg) { ... }
}
```

- `code = 0` 表示成功
- `traceId` 从 MDC 取，由 `TraceIdFilter` 写入
- 时间使用 ISO-8601 UTC

### 6.2 分页参数

- `page` 从 **1** 开始，`size` 默认 20，**最大 100**（超出抛 400）
- 返回 `PageResult<T> { list, page, size, total, totalPages }`
- 底层用 MyBatis-Plus `Page<T>`

### 6.3 错误码分段

| 区间 | 模块 |
|---|---|
| 0 | 成功 |
| 400 / 401 / 403 / 404 / 500 | HTTP 语义 |
| 1000-1999 | 认证与用户 |
| 2000-2999 | 核心业务 A（如项目/任务） |
| 3000-3999 | 评论、附件 |
| 4000-4999 | 审计、系统 |

错误码全部定义在 `ErrorCode` 枚举中，**禁止在代码里硬编码数字**。

### 6.4 异常处理

- 业务异常统一抛 `BusinessException(ErrorCode, msg)`，`extends RuntimeException`
- `GlobalExceptionHandler` 用 `@RestControllerAdvice` 兜底，覆盖：
    - `MethodArgumentNotValidException` → 400，返回首个字段错误
    - `BusinessException` → 对应业务码
    - `AccessDeniedException` → 403
    - `Exception` → 500，日志记录 traceId 与堆栈
- **禁止** `catch (Exception e) {}` 空捕获
- **禁止** 在 Controller 里 try-catch 业务异常

### 6.5 MyBatis-Plus 约定

- 实体主键：`@TableId(type = IdType.AUTO)`，字段 `Long id`
- 逻辑删除：字段 `deleted`，配置 `mybatis-plus.global-config.db-config.logic-delete-field=deleted`
- 自动填充：`createdAt` / `updatedAt` 用 `MetaObjectHandler`
- 分页插件：`MybatisPlusInterceptor` + `PaginationInnerInterceptor(DbType.MYSQL)`，统一在 `MybatisPlusConfig` 注册
- **禁止**在实体上使用 `@TableField(exist=false)` 承载业务数据；用 DTO 表达
- 复杂 SQL 优先写 XML（`resources/mapper/*.xml`），**禁止字符串拼接 SQL**

### 6.6 参数校验

- 全部使用 `jakarta.validation`：`@NotBlank`、`@NotNull`、`@Size`、`@Email`、`@Min`、`@Pattern`
- Controller 类上加 `@Validated`，入参加 `@Valid`
- 复杂业务规则放 Service，抛 `BusinessException`

### 6.7 DTO 转换

- **必须**用 MapStruct（`@Mapper(componentModel = "spring")`）
- 禁止手写 5 行以上的 setter 堆叠
- 转换器统一放 `module/<x>/convert/`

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

### 7.4 事务

- `@Transactional` 只加在 Service 的 **public** 方法上
- 明确 `rollbackFor = Exception.class`
- 只读方法加 `@Transactional(readOnly = true)`
- **禁止**在事务中做远程调用、文件 IO、发 MQ

### 7.5 注释

- 公共类、公共方法必须有 Javadoc（中文）
- 复杂逻辑必须注释「**为什么**」而非「做什么」
- 禁止 `// get id` 这类废话注释

---

## 8. 安全红线

- 密码必须 BCrypt（strength ≥ 10），**禁止**明文、MD5、可逆加密
- JWT 密钥从环境变量读取，**禁止**硬编码到任何文件
- 所有写接口必须 `@PreAuthorize` 权限校验，默认拒绝
- 文件上传必须校验：扩展名白名单 + MIME + 文件头 + 大小（≤10MB），重命名存储
- Redis 失败时降级为直接查库，不允许因缓存挂掉导致接口不可用
- 数据库访问全部参数化，**禁止** `${}` 拼接用户输入
- 生产环境 `spring.jpa.open-in-view=false`、`management.endpoints.web.exposure.include=health,info`

---

## 9. 数据库规范

- 所有变更通过 **Flyway**，脚本放 `src/main/resources/db/migration/`
- 命名：`V{序号}__{描述}.sql`（如 `V1__init_schema.sql`）
- **禁止**修改已发布的迁移脚本
- 每张业务表必须包含：`id`、`created_at`、`updated_at`、`deleted`
- 索引命名：`idx_表_字段`、`uk_表_字段`
- 表与字段必须有 `COMMENT`
- 字符集统一 `utf8mb4`，引擎 InnoDB

---

## 10. 测试要求

- Service 层必须有单元测试（Mockito mock Mapper）
- Controller 关键路径用 `@WebMvcTest` 覆盖参数校验与异常映射
- 集成测试用 Testcontainers 起 MySQL，`@SpringBootTest` 全链路
- Service 行覆盖率 ≥ 70%，核心业务分支覆盖率 ≥ 80%
- **必测场景**：登录成功/失败/锁定、令牌过期/伪造、非法状态流转、重复唯一键、分页越界、上传超限
- 测试之间相互独立，**禁止**顺序依赖

---

## 11. 交付与验收（DoD）

提交任何功能前自检：

- [ ] `mvn -B clean verify` 通过，无编译警告
- [ ] 新增接口有 Swagger 注解（`@Operation`、`@Schema`）
- [ ] 所有入参有 `jakarta.validation` 校验
- [ ] 无硬编码密钥、无 `System.out`、无空 catch
- [ ] 涉及表的变更附带 Flyway 脚本，本地空库可一键初始化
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
- ❌ 修改 `pom.xml` 中已锁定的版本号
- ❌ 删除或跳过已有测试
- ❌ 生成与表结构不一致的实体字段

---

## 13. 当前业务模块（由项目具体填写）

> 新建项目时需在此处补齐，帮助 Claude 理解业务边界。示例：

| 模块 | 职责 | 关键实体 |
|---|---|---|
| auth | 注册/登录/JWT/刷新/登出 | — |
| user | 用户资料、状态、角色分配 | `user` / `role` / `user_role` |
| project | 项目 CRUD、成员管理 | `project` / `project_member` |
| task | 任务 CRUD、指派、状态机 | `task` |
| comment | 任务评论 | `comment` |
| attachment | 文件上传下载 | `attachment` |
| audit | 操作审计（AOP + `@Async`） | `audit_log` |

**扩展预留**：消息推送、工作流引擎、多租户、ES 检索、报表导出——本期不实现，但设计时需预留接口（如 `Notifier`、`FileStorageService`）。

---

## 14. 附：核心公共类参考实现要求

以下类是全项目依赖的基石，实现质量直接决定整体质量：

- `R<T>`：统一响应，`ok()/fail()` 静态工厂，含 `traceId`、`timestamp`
- `PageResult<T>`：分页封装，`from(IPage<T>)` 转换方法
- `ErrorCode`：枚举，每项含 `code` 与 `message`，实现 `code()`/`message()`
- `BusinessException`：持有 `ErrorCode`，支持自定义 message
- `GlobalExceptionHandler`：`@RestControllerAdvice`，覆盖 6.4 中所有场景
- `TraceIdFilter`：`OncePerRequestFilter`，生成 traceId 写入 MDC 与响应头
- `MetaObjectHandler`：自动填充 `createdAt`/`updatedAt`
- `SecurityConfig`：无状态会话、放行登录/注册/文档路径、其余需认证、启用方法级安全

新增公共类前先确认 `common/` 下是否已有等价实现。