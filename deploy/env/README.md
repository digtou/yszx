# 环境变量说明（deploy/env）

依据 `docs/design/02.整体架构设计.md` 4.6。本文件说明 `deploy/env/.env` 中各变量的含义与必填项。

## 使用方式

```bash
cd deploy
cp env/.env.example env/.env     # 首次
# 按需修改 env/.env
docker compose --env-file env/.env up -d
```

`.env` 含真实口令，**不得提交到版本库**（已在根 `.gitignore` 中忽略）。

## 变量清单

### 项目

| 变量 | 默认 | 必填 | 说明 |
|---|---|---|---|
| `COMPOSE_PROJECT_NAME` | `yszx` | — | Compose 项目名，同时作为容器名与卷名前缀 |

### MySQL

| 变量 | 默认 | 必填 | 说明 |
|---|---|---|---|
| `MYSQL_VERSION` | `8.0.46` | — | 镜像 tag，锁定次版本避免意外升级 |
| `MYSQL_PORT` | `3307` | — | **宿主**映射端口。本机 3306 被 MySQL91 服务占用，故改用 3307；容器内仍为 3306 |
| `MYSQL_DATABASE` | `yszx` | ✅ | 初始库名，须与 `scripts/sql/schema.sql` 中的建库名一致 |
| `MYSQL_ROOT_PASSWORD` | — | ✅ | root 口令。**仅本地开发使用**，生产必须替换 |
| `MYSQL_USER` | `yszx` | ✅ | 业务账号，后端连接用此账号而非 root |
| `MYSQL_PASSWORD` | — | ✅ | 业务账号口令 |

### Redis

| 变量 | 默认 | 必填 | 说明 |
|---|---|---|---|
| `REDIS_VERSION` | `7.2-alpine` | — | 镜像 tag |
| `REDIS_PORT` | `6380` | — | **宿主**映射端口。6379 被 Docker Desktop 占用，故改用 6380；容器内仍为 6379 |
| `REDIS_PASSWORD` | 空 | — | 开发环境留空即无密码；**生产必须设置** |

Redis 承担的职责（见架构文档 2.5）：双端登录态、登出黑名单、短信验证码（60s）、AI 面试每日配额（TTL 至次日 0 点）、看板热点缓存（5 分钟）、接口限流计数。

### MinIO（S3 兼容对象存储）

| 变量 | 默认 | 必填 | 说明 |
|---|---|---|---|
| `MINIO_IMAGE` | `chainguard/minio` | — | 见下方「镜像来源说明」 |
| `MINIO_TAG` | `latest` | — | 建议上线前锁定到具体 RELEASE 版本 |
| `MINIO_API_PORT` | `9000` | — | S3 API 端口（后端 SDK 连接此端口） |
| `MINIO_CONSOLE_PORT` | `9001` | — | Web 管理控制台端口 |
| `MINIO_ROOT_USER` | — | ✅ | 访问密钥（AccessKey），长度 ≥ 8 |
| `MINIO_ROOT_PASSWORD` | — | ✅ | 私密密钥（SecretKey），长度 ≥ 8 |
| `MINIO_BUCKET` | `yszx` | — | 业务桶名，由后端首次启动创建 |

**镜像来源说明（重要）**

MinIO 官方已停止公开分发社区版镜像，实测结果：

- `minio/minio` → `denied`（仓库已从 Docker Hub namespace 移除）
- `quay.io/minio/minio` → `401 UNAUTHORIZED`
- `registry.min.io` → Harbor 私有仓库，需商业账号
- `dl.min.io` 二进制下载 → `410 Gone`

本项目改用 **`chainguard/minio`**，它是重新打包的 MinIO 官方二进制（`RELEASE.2026-11-23T00-10-37Z`，AGPLv3 许可），已验证健康检查、Console 与 S3 读写均正常。

> 若后续 MinIO 恢复公开分发，或改用云 OSS/COS，只需修改 `MINIO_IMAGE` / `MINIO_TAG` 与后端 `StorageService` 配置——代码按 S3 兼容协议实现，不锁定供应商（架构文档 D8）。

### 时区

| 变量 | 默认 | 说明 |
|---|---|---|
| `TZ` | `Asia/Shanghai` | 容器系统时区 |

注意：**数据库存储统一为 UTC**（`--default-time-zone=+00:00`），展示层与每日 AI 配额按 `Asia/Shanghai` 自然日换算（决策 D17）。`TZ` 只影响容器内日志时间戳，不影响数据存储时区。

## 端口占用说明

本机已有服务占用了常用端口，因此做了如下调整：

| 服务 | 容器内 | 宿主映射 | 占用方 |
|---|---|---|---|
| MySQL | 3306 | **3307** | 本机 MySQL91 服务 |
| Redis | 6379 | **6380** | Docker Desktop 后端 |
| MinIO API | 9000 | 9000 | 空闲 |
| MinIO Console | 9001 | 9001 | 空闲 |

后端 `application-dev.yml` 请按**宿主映射端口**连接：`127.0.0.1:3307` / `127.0.0.1:6380` / `127.0.0.1:9000`。
