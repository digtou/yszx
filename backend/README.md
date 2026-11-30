# 云枢智学后端（backend）

模块化单体（Modular Monolith），依据 `docs/design/02.整体架构设计.md`（D1~D23）。

## 技术栈

Java 17（本机 Temurin JDK 17，`C:\Program Files\Eclipse Adoptium\jdk-17.0.21.10002-hotspot`）· Spring Boot 3.3 · Spring Security + JWT（双端独立令牌）· MyBatis-Plus · MySQL 8 · Redis 7 · MinIO（S3）· EasyExcel · springdoc-openapi

## 启动

前置：Docker 基础设施已启动（`deploy/docker-compose.yml`：MySQL 3307 / Redis 6380 / MinIO 9000），数据库已由 `scripts/sql/schema.sql` 初始化。

```bash
# 本地低内存环境建议限制 Maven 堆
export MAVEN_OPTS="-Xmx768m"
mvn spring-boot:run

# 或打包运行
mvn -DskipTests package && java -Xmx512m -jar target/yszx-backend-0.0.1-SNAPSHOT.jar
```

健康自检（无需登录）：

- `GET /api/portal/v1/health` / `GET /api/admin/v1/health` → `{code:0,data:{mysql,redis,...}}`
- 接口文档：`GET /v3/api-docs`（OpenAPI 契约源，D21）、`GET /swagger-ui.html`

## 目录

```
src/main/java/com/yunshu/zhixue/
├── YunshuZhixueApplication.java   # 启动类（@MapperScan modules/**）
├── common/        # response（ApiResponse/PageResult）、exception（ErrorCode/BizException/全局处理器）、enums、constant、util
├── config/        # MyBatis-Plus、Redis、Security（双端过滤链）、OpenAPI、对象存储
├── security/      # JwtTokenProvider、双端 JWT 过滤器、@RequirePermission、AccountLoader 扩展点
├── modules/       # 12 个领域模块（auth/system/student/subject/course/question/interviewbank/route/study/interview/stats/ai），包内 controller(admin|portal)/service/mapper/entity/dto/convert
└── support/       # 横切支撑（HealthController 等）
```

## 关键约定（对接设计文档）

| 项 | 落点 |
|---|---|
| 统一响应 | `ApiResponse`：`{code,message,data,fieldErrors?,fileErrors?}`（04 §2.3） |
| 业务错误码 | `ErrorCode` 枚举：1xxxx 通用 / 2xxxx 学员端 / 3xxxx 管理端（04 附录 B） |
| 参数校验 | Jakarta Validation，失败 400 + 10000 + fieldErrors（04 §2.6） |
| 分页 | `PageResult`：page 从 1 起、默认 10、上限 100（04 §2.4，`MybatisPlusConfig` 设 maxLimit=100） |
| 逻辑删除 | MyBatis-Plus 全局配置（`application.yml`），全站 `delete_flag`（03 §6） |
| 双端鉴权 | `SecurityConfig` 两条过滤链：`/api/portal/**` 与 `/api/admin/**` 独立密钥、独立 issuer；匿名路径见 `SecurityConstants.PORTAL_PERMIT_ALL / ADMIN_PERMIT_ALL` |
| 权限码 | `@RequirePermission("question:edit")`，超管直接放行（04 §2.8） |
| 账号装载 | `AccountLoader` 接口（按 aud 区分）——**auth 模块开发时提供实现**，注入后即生效 |
| Redis Key | `common/constant/RedisKeys` 统一命名（04 §2.12） |
| 阈值常量 | `common/constant/AppConstants`（面试配额 5 次/日、简答 ≥6 分等，02 D13 固定常量） |

## 待接入点（骨架 → 业务）

1. **AccountLoader 实现**（`modules/auth`）：学员端按 `student.id` 查状态（禁用返回 empty）；管理端按 `admin_user.id` 装载 `role.code` + 叶子权限码（04 X9）。
2. **auth 接口**：P-A01~P-A08、A-A01~A-A04（JwtTokenProvider 签发/校验已就绪，配好 `APP_JWT_*_SECRET` 即可用）。
3. **23 张表实体/Mapper**（`modules/**/entity`、`mapper`）：按 03 §4 表结构生成，主键自增、`delete_flag` 逻辑删除由配置统一接管。
4. **MinIO 桶初始化**：`StorageProperties` 已就绪，上传服务（P-M05/A-F01）落地时首次启动建桶 `yszx`。
5. **内置超管初始化器**：按 04 Q9/03 §9-5，用 `app.default-password` 重置 `admin` 的占位哈希（`BuiltinAdminInitializer`）。

## 环境变量

| 变量 | 说明 | 默认（dev） |
|---|---|---|
| `MYSQL_HOST/PORT/DATABASE/USER/PASSWORD` | MySQL 连接 | 127.0.0.1/3307/yszx/yszx/yszx_dev_pwd |
| `REDIS_HOST/PORT/PASSWORD` | Redis | 127.0.0.1/6380/空 |
| `MINIO_ENDPOINT/ROOT_USER/ROOT_PASSWORD/BUCKET` | MinIO | http://127.0.0.1:9000/yszx_minio/yszx_minio_dev_pwd/yszx |
| `APP_JWT_PORTAL_SECRET` / `APP_JWT_ADMIN_SECRET` | 双端 JWT 密钥（≥32 字节） | dev 占位值 |
| `APP_DEFAULT_PASSWORD` | 内置超管初始密码 | admin123456（仅 dev） |

> 生产环境所有口令与密钥必须由部署平台注入（`application-prod.yml` 无默认值）。
