# 云枢智学

AI 赋能的智能面试训练平台：刷题 → 错题 → AI 面试 → 报告 → 补强的训练闭环。

## 目录

```
云枢智学/
├── CLAUDE.md        # 项目协作规则
├── docs/            # 需求文档、设计文档（01~05）、规范（rules）
├── backend/         # 后端服务（Spring Boot 3 模块化单体，/api/portal/v1 + /api/admin/v1）
├── portal-web/      # 学员端前端（Vue 3 + Vite + Element Plus）
├── admin-web/       # 管理端前端（Vue 3 + Vite + Element Plus，/admin）
├── deploy/          # Docker Compose（MySQL/Redis/MinIO）与 Nginx 配置
├── prototype/       # 页面原型（只读参考，不参与构建）
└── scripts/sql/     # schema.sql（23 张表 + 种子数据，已随容器初始化执行）
```

## 快速开始

### 1. 基础设施（Docker）

```bash
cd deploy
cp env/.env.example env/.env   # 首次（.env 已按本机端口调整：MySQL 3307 / Redis 6380）
docker compose --env-file env/.env up -d
```

### 2. 后端

```bash
cd backend
mvn spring-boot:run              # 内存紧张时：export MAVEN_OPTS="-Xmx768m"
# 健康自检：curl http://127.0.0.1:8080/api/portal/v1/health
```

### 3. 学员端 / 管理端

```bash
cd portal-web
corepack pnpm install            # packageManager 已固定 pnpm@9.15.9
corepack pnpm dev                # http://localhost:5173

cd ../admin-web
corepack pnpm install
corepack pnpm dev                # http://localhost:5174
```

## 当前状态（骨架阶段）

- ✅ 后端可启动：双端过滤链 / 统一响应与异常 / MyBatis-Plus（逻辑删除+分页+自动填充）/ Redis / MinIO 配置 / OpenAPI / 12 个模块包结构 / 健康检查
- ✅ 两端前端可启动：路由与守卫、Pinia、axios 统一封装、登录页与布局骨架、管理端权限菜单/指令、占位页面
- ⏳ 业务接口与页面：待按 04 接口契约逐个模块接入（详见 backend/README.md「待接入点」）

## 端口约定（本机开发）

| 服务 | 地址 |
|---|---|
| 后端 API | http://127.0.0.1:8080 |
| Swagger UI | http://127.0.0.1:8080/swagger-ui.html |
| 学员端 dev | http://localhost:5173 |
| 管理端 dev | http://localhost:5174 |
| MySQL | 127.0.0.1:3307（容器内 3306） |
| Redis | 127.0.0.1:6380 |
| MinIO | 9000（API）/ 9001（Console） |
