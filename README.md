# todo-backend

基于 Spring Boot 3.3.5、MyBatis-Plus、MySQL 与 Flyway 的待办应用后端。当前已实现「用户」「任务」「积分商城」「专注模式」「排行榜」模块：用户注册、登录、当前用户资料、JWT 访问令牌，登录用户任务的创建/按日期查询/全量更新/删除，商城概况、礼品兑换与兑换记录，任务/自由专注的开始、当前活跃会话查询、心跳、暂停、继续、终止、完成和心跳超时自动暂停，日榜/周榜排行榜、当前用户排名与 Redis 缓存刷新，以及个人周专注统计、连续专注天数、专注奖励 outbox/Kafka 消费和积分自动入账。

## 已实现接口

| 方法 | 路径 | 用途 | 认证 | 成功状态 |
| --- | --- | --- | --- | --- |
| `POST` | `/api/auth/register` | 注册并登录 | 否 | `201` |
| `POST` | `/api/auth/login` | 登录 | 否 | `200` |
| `GET` | `/api/users/me` | 获取当前用户信息 | 是 | `200` |
| `PATCH` | `/api/users/me` | 更新当前用户昵称/头像 | 是 | `200` |
| `GET` | `/api/tasks?date=YYYY-MM-DD` | 查询当前用户某日任务 | 是 | `200` |
| `POST` | `/api/tasks` | 新增当前用户任务 | 是 | `201` |
| `PUT` | `/api/tasks/{id}` | 全量更新当前用户任务 | 是 | `200` |
| `DELETE` | `/api/tasks/{id}` | 物理删除当前用户任务 | 是 | `204` |
| `GET` | `/api/mall/overview` | 获取商城概况与礼品 | 是 | `200` |
| `POST` | `/api/mall/items/{itemId}/redemptions` | 兑换礼品 | 是 | `201` |
| `GET` | `/api/mall/redemptions` | 查看当前用户兑换记录 | 是 | `200` |
| `POST` | `/api/focus-sessions/start` | 开始任务/自由专注 | 是 | `201` |
| `GET` | `/api/focus-sessions/active` | 获取当前活跃会话 | 是 | `200` |
| `POST` | `/api/focus-sessions/{id}/heartbeat` | 心跳结算 | 是 | `200` |
| `POST` | `/api/focus-sessions/{id}/pause` | 暂停 | 是 | `200` |
| `POST` | `/api/focus-sessions/{id}/resume` | 继续 | 是 | `200` |
| `POST` | `/api/focus-sessions/{id}/terminate` | 终止 | 是 | `200` |
| `POST` | `/api/focus-sessions/{id}/complete` | 完成 | 是 | `200` |
| `GET` | `/api/leaderboard?period=daily` | 获取当前日榜/周榜 | 是 | `200` |
| `GET` | `/api/users/me/focus-stats/weekly` | 当前自然周每日专注统计 | 是 | `200` |
| `GET` | `/api/users/me/focus-streak` | 有效连续专注天数 | 是 | `200` |

认证使用 `Authorization: Bearer <accessToken>`。令牌有效期 7 天，本期不提供登出、刷新令牌或令牌撤销接口。

## 环境要求

- JDK 17（当前构建基线；升级到 JDK 21 需同步 `pom.xml`、CI 与文档）
- Maven 3.9+
- MySQL 8.0+，字符集 `utf8mb4`
- Redis 7.x（专注超时扫描/排行榜/outbox 的分布式锁与缓存；未启动时读接口按模块返回 503）
- Kafka 3.7+（`localhost:9092`，topic `focus.settled`，consumer group `focus-reward-consumer`）
- Docker（可选，用于启动本地 MySQL/Redis，以及运行 Testcontainers 集成测试）

> 国内网络建议配置 Maven 国内镜像，避免依赖下载卡住。示例见 [docs/maven-settings.example.xml](docs/maven-settings.example.xml)。下载缺失依赖可用 `mvn -s docs/maven-settings.example.xml -Dmaven.repo.local=.m2/repository ...`；若缓存原本来自 Maven Central，直接用 `mvn -o`，不要混用不同 settings。

## 快速启动

1. 准备数据库环境变量。`JWT_SECRET` 必须提供，且不少于 32 字节：

```bash
cp .env.example .env
# 修改 .env 中的本地数据库密码
```

应用会尝试从**项目根目录**的 `.env` 按 properties 格式读取配置（`spring.config.import=optional:file:.env[.properties]`），因此 IDEA 直接 Debug 也可以。系统环境变量优先级高于 `.env`；生产环境不要依赖 `.env`。

也可以用 shell 导出变量：

```bash
export JWT_SECRET="$(openssl rand -base64 48)"
export DB_URL="jdbc:mysql://127.0.0.1:3306/todo_backend?useUnicode=true&characterEncoding=utf8&serverTimezone=UTC&useSSL=false&allowPublicKeyRetrieval=true"
export DB_USERNAME=todo
export DB_PASSWORD="替换为 .env 中的 MYSQL_PASSWORD"
```

> IDEA 的 Debug 工作目录默认是项目根目录；如果改过 Working directory，需要把 `.env` 放到该目录，或直接在 Run Configuration 的 Environment variables 中配置 `JWT_SECRET` 等变量。

2. 启动 MySQL（或使用本机已有 MySQL）：

```bash
docker compose up -d mysql
```

3. 启动应用：

```bash
mvn spring-boot:run
# 或
mvn -B clean package -DskipTests
java -jar target/todo-backend-0.0.1-SNAPSHOT.jar
```

Flyway 会在启动时自动创建 `users` 表。接口默认监听 `8080`，可通过 `SERVER_PORT` 修改。

## 配置项

| 环境变量 | 必填 | 默认值 | 说明 |
| --- | --- | --- | --- |
| `JWT_SECRET` | 是 | 无 | 令牌签名密钥，至少 32 字节；生产环境必须使用独立随机值 |
| `JWT_TTL` | 否 | `7d` | 访问令牌有效期，Spring Duration 格式 |
| `DB_URL` | 否 | 本机 `todo_backend` | JDBC URL，默认 `serverTimezone=UTC` |
| `DB_USERNAME` | 否 | `root` | 数据库用户名 |
| `DB_PASSWORD` | 否 | 空 | 数据库密码 |
| `SERVER_PORT` | 否 | `8080` | HTTP 端口 |
| `CORS_ALLOWED_ORIGINS` | 否 | `http://localhost:5173,http://127.0.0.1:5173` | 允许的前端来源，逗号分隔 |
| `REDIS_HOST` | 否 | `127.0.0.1` | Redis 地址（超时扫描锁） |
| `REDIS_PORT` | 否 | `6379` | Redis 端口 |
| `REDIS_PASSWORD` | 否 | 空 | Redis 密码 |
| `FOCUS_TIMEOUT_SCAN_ENABLED` | 否 | `true` | 是否开启心跳超时扫描 |
| `FOCUS_TIMEOUT_SCAN_INTERVAL_MS` | 否 | `10000` | 扫描间隔（毫秒） |
| `LEADERBOARD_REFRESH_INTERVAL_MS` | 否 | `20000` | 排行榜刷新间隔（毫秒） |
| `LEADERBOARD_INITIAL_DELAY_MS` | 否 | `0` | 排行榜启动初始延迟（毫秒） |
| `KAFKA_BOOTSTRAP_SERVERS` | 否 | `localhost:9092` | Kafka 地址 |
| `FOCUS_OUTBOX_ENABLED` | 否 | `true` | 是否开启专注奖励 outbox 发布 |
| `FOCUS_KAFKA_TOPIC` | 否 | `focus.settled` | 专注结算事件 topic |
| `FOCUS_KAFKA_CONSUMER_GROUP` | 否 | `focus-reward-consumer` | 专注奖励消费组 |

不要把真实密钥或数据库密码写入 `application.yml` 并提交。

## 测试

```bash
# 单元测试 + WebMvc 测试；不需要数据库和 Docker
mvn -B clean verify

# Testcontainers 全链路测试；需要 Docker，首次会拉取 mysql:8.4
RUN_INTEGRATION_TESTS=true mvn -B test -Dtest=UserApiIntegrationTest,TaskApiIntegrationTest,MallApiIntegrationTest,FocusApiIntegrationTest
```

集成测试默认跳过，避免没有 Docker 的环境构建失败。

> 测试数据规范：不要在共享数据库中执行删库、删表、清表或删除既有数据的操作。只插入带 `it_`/`test_` 前缀和随机后缀的测试数据，测试结束后按主键精确删除本次新增数据；优先使用 Testcontainers 临时数据库。

## 文档与接口调试

- 用户模块接口、表结构、安全约束与实现决策：[docs/user-module.md](docs/user-module.md)
- 任务模块接口、表结构、隔离规则与实现决策：[docs/task-module.md](docs/task-module.md)
- 积分商城接口、积分流水与兑换快照：[docs/mall-module.md](docs/mall-module.md)
- 专注模式状态机、锁顺序、自动暂停与活跃会话查询：[docs/focus-module.md](docs/focus-module.md)
- 排行榜统计口径、Redis 缓存、Redisson 锁与刷新任务：[docs/leaderboard-module.md](docs/leaderboard-module.md)
- 个人周统计、连续天数、奖励 outbox 与 Kafka 消费：[docs/focus-rewards-module.md](docs/focus-rewards-module.md)
- Swagger UI：`http://localhost:8080/swagger-ui.html`
- OpenAPI JSON：`http://localhost:8080/v3/api-docs`

## 常用命令

```bash
mvn -B clean compile
mvn -B clean verify
mvn -B clean package -DskipTests
docker compose up -d mysql redis
docker compose down
```
