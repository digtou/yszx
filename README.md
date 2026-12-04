# 云枢智学

**AI 赋能的智能面试训练平台** —— 打通「刷题 → 错题 → AI 面试 → 评估报告 → 查漏补缺」的完整训练闭环，面向学员的沉浸式学习与面向管理员的内容运营双端一体。

![Spring Boot](https://img.shields.io/badge/Spring%20Boot-3.3-brightgreen)
![Vue 3](https://img.shields.io/badge/Vue-3.5-42b883)
![Element Plus](https://img.shields.io/badge/Element%20Plus-2.14-409eff)
![MySQL](https://img.shields.io/badge/MySQL-8-00758f)
![Redis](https://img.shields.io/badge/Redis-7-d82c20)
![Java](https://img.shields.io/badge/Java-17-e76f00)
![License](https://img.shields.io/badge/内部项目-教学使用-lightgrey)

---

## 目录

- [界面预览](#界面预览)
- [功能全景](#功能全景)
- [技术架构](#技术架构)
- [快速开始](#快速开始)
- [端口约定](#端口约定)
- [质量保障](#质量保障)
- [文档导航](#文档导航)

---

## 界面预览

### 学员端（杂志编辑风 · AI 面试为复古终端驾驶舱）

| | |
|:---:|:---:|
| **登录页**<br/>墨色封面 + 纸面表单 | **首页**<br/>封面式 Hero + 数据带 + 章节化版式 |
| ![](docs/screenshots/portal-login.png) | ![](docs/screenshots/portal-home.png) |
| **题库中心**<br/>学科 → 阶段 → 题目 三级浏览 | **学习路线**<br/>学科卡片 + 路线进度 |
| ![](docs/screenshots/portal-questions.png) | ![](docs/screenshots/portal-routes.png) |
| **练习模式**<br/>顺序 / 随机 / 考试 · 题量 10·20·50 自选 | **AI 面试配置**<br/>方向 / 难度 / 题量 / 配额 |
| ![](docs/screenshots/portal-practice-modes.png) | ![](docs/screenshots/portal-interview-config.png) |
| **AI 面试进行中**<br/>终端驾驶舱：倒计时 / 状态灯 / COMMS 频道 | **面试评估报告**<br/>分级色环 + 6 维能力 + 逐题回放 |
| ![](docs/screenshots/portal-interview-chat.png) | ![](docs/screenshots/portal-interview-report.png) |
| **考试成绩单**<br/>30 分钟限时 · 交卷统一判分 | |
| ![](docs/screenshots/portal-exam-summary.png) | |

### 管理端

| | |
|:---:|:---:|
| **数据看板**<br/>统计卡趋势 + 增长曲线 + 学科分布 + 最近活动 | **题库管理**<br/>七项统计 + 筛选 + 审核 / 上下架 / 导入导出 |
| ![](docs/screenshots/admin-dashboard.png) | ![](docs/screenshots/admin-questions.png) |
| **学习路线**<br/>数据条卡片 + 课程管理 | |
| ![](docs/screenshots/admin-routes.png) | |

---

## 功能全景

### 学员端（portal-web，`/`）

| 模块 | 能力 |
|---|---|
| **首页** | 封面式 Hero、平台数据、快捷入口（规划路线 → 随机刷题 → 继续上次 → AI 面试）、核心功能、继续学习（连续天数 / 正确率 / 近 7 天柱图）、热门阶段（3 排折叠）、AI 面试专题 |
| **学习路线** | 9 大学科卡片（路线数 / 课程数 / 进度）、路线课程有序学习、完成进度持久化 |
| **题库中心** | 学科 → 阶段 → 题目三级浏览；题目详情（选项 / 解析 / 答题统计）；携带作用域直达练习 |
| **刷题练习** | **顺序 / 随机 / 考试** 三模式；题量 **10 / 20 / 50** 自选；客观题离题即判、简答 AI 批改；**考试模式 30 分钟倒计时、交卷前不判分、交卷后统一判分出成绩单**（到时自动交卷、断点续练）；进度本地持久化 |
| **错题本** | 自动收录 → 复习标记（待复习 / 已掌握）→ 错题重做组卷；再次答错自动回退 |
| **AI 面试** | 固定开场自我介绍（不计题数）→ 按作答上下文**动态抽题** → 每题 0~2 轮**追问** → 全部答完**统一评分**生成报告；SSE 实时流式推进、语音播报 / 语音输入（Web Speech API）、每日 5 次配额、面试记录与报告回放 |
| **个人中心** | 资料 / 密码 / 头像（前端裁剪压缩）、学习数据总览 |

### 管理端（admin-web，`/admin`）

| 模块 | 能力 |
|---|---|
| **数据看板** | 4 统计卡（近 7 天趋势）+ 用户增长折线（7/30/90 切换）+ 题目学科分布环图 + 最近活动；指标 5 分钟热点缓存 |
| **学科管理** | 学科卡片（课程 / 路线 / 题目统计）、阶段增删改与启停、上下移、主题色 |
| **B 站课程库** | 筛选 / 新增编辑 / **Excel 批量导入**（两段式：逐行校验整份拒绝 → 预览 → 确认，Excel 为权威数据源）/ 模板下载 |
| **题库管理** | 七项统计、条件筛选、**Excel 导入导出**（14 列可回灌）、审核（通过上架 / 驳回）、上下架状态机、批量操作 |
| **面试题库** | 手工录入 / 编辑 / 删除、关键词与学科筛选、Excel 两段式导入 |
| **学习路线** | 路线卡片（数据条）、基本信息 + 课程库追加 / 排序 / 移除、启停、预览 |
| **学员管理** | 模糊筛选、启禁用、详情学习统计、AI 面试记录、Excel 导出 |
| **系统管理** | 用户管理（内置超管保护）、角色权限（9 组 33 项权限树）、操作日志（AOP 落库 / 筛选 / CSV 导出 / 清空）、系统设置 |

---

## 技术架构

### 技术选型

| 层 | 选型 |
|---|---|
| 后端 | Java 17 · Spring Boot 3.3 · Spring Security + **双端独立 JWT** · MyBatis-Plus（逻辑删除 / 分页 / 自动填充） |
| 存储 | MySQL 8（23 张表）· Redis 7（会话 / 配额 / 看板缓存 / 面试暂存 / 导入预览）· MinIO（S3 对象存储） |
| AI | 协议无关 `AiChatClient`（Anthropic Messages / OpenAI 兼容自动识别）· 简答 AI 批改 · 面试动态出题 / 追问决策 / 统一评分 / 报告生成 |
| 实时 | **SSE**（面试推进流，心跳 + 幂等重推防重复抽题） |
| 前端 | Vue 3.5 + Vite + TypeScript + Pinia + Element Plus；学员端 **ECharts** 图表 |
| 部署 | Docker Compose（MySQL / Redis / MinIO）+ Nginx 同域分区（`/` 学员端 · `/admin` 管理端） |

### 关键设计

- **双端隔离**：学员端 / 管理端各自签发与验签的 JWT（独立密钥与 issuer），互不通用；登出黑名单 + 按账号状态即时失效。
- **RBAC**：9 组 33 项权限树，`@RequirePermission` 注解式鉴权（超管直通），前端菜单 / 按钮按权限码显隐。
- **AI 面试流水线**：发起不落库 → Redis 暂存会话（TTL 24h）→ SSE 逐题推进（AI 决策 + 服务端强制规则兜底）→ finish 单事务统一评分（单题小输出防截断、失败重试 → 关键词降级）→ 报告落库。
- **练习两阶段提交**：判分（含简答 AI 批改）在数据库事务外完成，落库走短事务 + 死锁自动重试——批量交卷不持长锁。
- **看板缓存**：指标与趋势 Redis 5 分钟，最近活动强实时不缓存。
- **评分口径**：综合评分 = 已答主问题平均分（未答 0 分落行不计入）；回答准确度 = 已答中 ≥6 分占比；开场白 / 追问不单独计分。
- **统一规范**：`ApiResponse {code,message,data}` + 1xxxx/2xxxx/3xxxx 错误码、分页 1 起默认 10 上限 100、全站 `delete_flag` 逻辑删除、Redis Key 统一命名。

### 目录结构

```
云枢智学/
├── CLAUDE.md               # 项目协作规则（需求确认 / 设计同步 / 开发规范）
├── README.md
├── docs/
│   ├── 云枢智学-需求文档.md  # 需求规格（含权限树 9 组 33 项）
│   ├── design/              # 01 功能模块 · 02 整体架构 · 03 数据库 · 04 API · 05 评审结果
│   ├── rules/               # api-rules.md · database-rules.md
│   └── screenshots/         # README 截图
├── backend/                 # 模块化单体（详见 backend/README.md）
│   └── src/.../modules/     # auth · system · student · subject · course · question
│                            # interviewbank · route · study · interview · stats · ai
├── portal-web/              # 学员端前端（Vue 3 + Vite，dev :5173）
├── admin-web/               # 管理端前端（Vue 3 + Vite，dev :5174 → /admin）
├── deploy/                  # docker-compose + env/.env（密钥仅经环境变量注入）+ nginx
├── scripts/sql/schema.sql   # 23 张表 + 权限 / 角色 / 业务种子数据
├── prototype/               # 页面原型（只读参考，不参与构建）
└── Temp/claude/             # 开发期 E2E 与浏览器验证脚本（非生产代码）
```

---

## 快速开始

### 环境要求

JDK 17 · Maven 3.9+ · Node 20+（`corepack` 启用 pnpm 9）· Docker + Compose

### 1. 基础设施（MySQL / Redis / MinIO）

```bash
cd deploy
cp env/.env.example env/.env   # 首次；.env 已按本机端口调整（MySQL 3307 / Redis 6380）
docker compose --env-file env/.env up -d
```

数据库由 `scripts/sql/schema.sql` 随容器初始化（23 张表 + 权限与业务种子数据）。

### 2. 后端

```bash
cd backend
export MAVEN_OPTS="-Xmx768m"   # 内存紧张时
mvn spring-boot:run

# 健康自检（无需登录）
curl http://127.0.0.1:8080/api/portal/v1/health
```

- AI 能力（面试出题 / 简答批改 / 报告）依赖 `deploy/env/.env` 中的 `APP_AI_*`（`BASE_URL` / `MODEL` / `API_KEY`），**密钥只经环境变量注入，不入库、不入码**。
- 接口文档：`http://127.0.0.1:8080/swagger-ui.html`（OpenAPI 契约源 `/v3/api-docs`）。

### 3. 前端（学员端 / 管理端）

```bash
cd portal-web
corepack pnpm install          # packageManager 已固定 pnpm@9.15.9
corepack pnpm dev              # http://localhost:5173

cd ../admin-web
corepack pnpm install
corepack pnpm dev              # http://localhost:5174/admin
```

### 4. 演示账号

| 端 | 账号 | 密码 |
|---|---|---|
| 管理端 | `admin` | `admin123456`（dev 默认，`APP_DEFAULT_PASSWORD`） |
| 学员端 | `13800000001` | `student123456` |

---

## 端口约定（本机开发）

| 服务 | 地址 |
|---|---|
| 后端 API | http://127.0.0.1:8080 |
| Swagger UI | http://127.0.0.1:8080/swagger-ui.html |
| 学员端 dev | http://localhost:5173 |
| 管理端 dev | http://localhost:5174/admin |
| MySQL | 127.0.0.1:3307（容器内 3306） |
| Redis | 127.0.0.1:6380 |
| MinIO | 9000（API）/ 9001（Console） |

---

## 质量保障

| 层 | 手段 | 代表用例 |
|---|---|---|
| API E2E | Python + 真实库 / Redis 断言（`Temp/claude/subject-e2e/`） | AI 面试全流程 **82 项**（固定开场白 / 动态抽题 / 追问上限 / 统一评分口径 / 中途 finish 0 分不计均分）；数据看板 **40 项**（真值比对 / 缓存 TTL / 口径） |
| 浏览器 E2E | Playwright（Edge headless，`Temp/claude/browser-verify/`） | 面试全流程回归、编辑风视觉断言、考试模式交卷 + 判分弹窗、题量自选、阶段折叠、语音识别 mock |
| 静态检查 | `vue-tsc --noEmit`（双端）· `mvn clean package` | 每次改动全量通过 |
| 数据夹具 | 用前清理、用后恢复基线（9101 学员 2 条种子记录等） | 测试不污染业务数据 |

---

## 文档导航

| 文档 | 内容 |
|---|---|
| [docs/云枢智学-需求文档.md](docs/云枢智学-需求文档.md) | 需求规格：双端功能、权限树（9 组 33 项）、交互规则 |
| [docs/design/01.功能模块梳理.md](docs/design/01.功能模块梳理.md) | 模块清单、信息架构、已确认决策（C1~C4 等） |
| [docs/design/02.整体架构设计.md](docs/design/02.整体架构设计.md) | 技术栈、目录、横切设计、D1~D23 决策 |
| [docs/design/03.数据库设计.md](docs/design/03.数据库设计.md) | 23 张表结构、口径与索引 |
| [docs/design/04.API接口设计.md](docs/design/04.API接口设计.md) | 135 个接口契约（学员端 39 + 管理端 96）、错误码附录 |
| [docs/design/05.设计方案评审结果.md](docs/design/05.设计方案评审结果.md) | 方案评审与确认记录 |
| [docs/rules/api-rules.md](docs/rules/api-rules.md) · [database-rules.md](docs/rules/database-rules.md) | API / 数据库设计规范 |
| [backend/README.md](backend/README.md) | 后端模块结构与关键约定 |

---

## 开发规范

项目协作规则见 [CLAUDE.md](CLAUDE.md)：需求不确定先交互确认（一轮一问、给候选与倾向）；设计变更同步回写所有受影响文档；Java / Vue 分层与命名规范；API 与数据库设计须遵循 `docs/rules/` 下对应规范；密钥仅经环境变量，严禁入库入码。
