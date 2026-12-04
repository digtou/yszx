-- ============================================================
-- 云枢智学（yszx）数据库初始化脚本
-- 版本：v1.0（阶段 3 · 数据库设计）
-- 依据：docs/design/03.数据库设计.md
-- 规范：docs/rules/database-rules.md
-- 环境：MySQL 8.0+ / InnoDB / utf8mb4 / utf8mb4_0900_ai_ci
--
-- 说明：
--   1. 全库禁止物理外键（FOREIGN KEY），表间以 <实体>_id 逻辑关联，
--      关联校验与业务完整性由应用层（Service 事务）维护。
--   2. 时间字段统一按 UTC 存储，展示层转换为 Asia/Shanghai；
--      created_at / updated_at 由数据库默认值与 MyBatis-Plus 自动填充共同维护。
--   3. 除 operation_log、role_permission、system_setting 三张例外表外，
--      其余业务表均带 delete_flag，统一逻辑删除。
--   4. 本脚本包含 DROP TABLE IF EXISTS，仅用于初始化 / 开发环境；
--      生产环境请勿直接执行，应改用增量迁移脚本。
-- ============================================================

SET NAMES utf8mb4;
SET time_zone = '+00:00';

CREATE DATABASE IF NOT EXISTS `yszx`
  DEFAULT CHARACTER SET utf8mb4
  DEFAULT COLLATE utf8mb4_0900_ai_ci;

USE `yszx`;

-- ============================================================
-- 0. 清理旧表（按依赖倒序）
-- ============================================================
DROP TABLE IF EXISTS `system_setting`;
DROP TABLE IF EXISTS `operation_log`;
DROP TABLE IF EXISTS `role_permission`;
DROP TABLE IF EXISTS `permission`;
DROP TABLE IF EXISTS `role`;
DROP TABLE IF EXISTS `admin_user`;
DROP TABLE IF EXISTS `interview_report`;
DROP TABLE IF EXISTS `interview_question_score`;
DROP TABLE IF EXISTS `interview_record`;
DROP TABLE IF EXISTS `wrong_question`;
DROP TABLE IF EXISTS `practice_record`;
DROP TABLE IF EXISTS `route_course_completion`;
DROP TABLE IF EXISTS `route_course`;
DROP TABLE IF EXISTS `learning_route`;
DROP TABLE IF EXISTS `interview_topic`;
DROP TABLE IF EXISTS `interview_question`;
DROP TABLE IF EXISTS `question_option`;
DROP TABLE IF EXISTS `question`;
DROP TABLE IF EXISTS `course_subject`;
DROP TABLE IF EXISTS `course`;
DROP TABLE IF EXISTS `stage`;
DROP TABLE IF EXISTS `subject`;
DROP TABLE IF EXISTS `student`;

-- ============================================================
-- 1. 学员端账号（auth / student）
-- ============================================================

-- 1.1 学员表
CREATE TABLE `student` (
  `id`                   BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  `mobile`               VARCHAR(11)     NOT NULL                COMMENT '手机号（11 位），登录账号',
  `password_hash`        VARCHAR(100)    NOT NULL                COMMENT '密码哈希（BCrypt）',
  `nickname`             VARCHAR(50)     NOT NULL                COMMENT '用户名/昵称（注册时应用层赋默认值）',
  `avatar`               VARCHAR(500)    NULL                    COMMENT '头像 URL（MinIO 直链）',
  `email`                VARCHAR(100)    NULL                    COMMENT '邮箱（全局唯一，允许多行 NULL）',
  `gender`               TINYINT         NOT NULL DEFAULT 0      COMMENT '性别：0 保密 / 1 男 / 2 女',
  `preferred_subject_id` BIGINT UNSIGNED NULL                    COMMENT '偏好学科 → subject.id（D3-4）',
  `guide_finished`       TINYINT         NOT NULL DEFAULT 0      COMMENT '新手引导是否看过：0 否 / 1 是（D3-4）',
  `status`               TINYINT         NOT NULL DEFAULT 1      COMMENT '状态：1 已启用 / 0 已禁用',
  `last_login_at`        DATETIME        NULL                    COMMENT '最后登录时间（UTC）',
  `created_at`           DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间（UTC）',
  `updated_at`           DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间（UTC）',
  `delete_flag`          TINYINT         NOT NULL DEFAULT 0      COMMENT '逻辑删除：0 未删除 / 1 已删除',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_student_mobile` (`mobile`),
  UNIQUE KEY `uk_student_email` (`email`),
  KEY `idx_student_created_at` (`created_at`),
  KEY `idx_student_status` (`status`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='学员表';

-- ============================================================
-- 2. 内容管理（subject / course / question / interviewbank / route）
-- ============================================================

-- 2.1 学科表
CREATE TABLE `subject` (
  `id`          BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  `name`        VARCHAR(50)     NOT NULL                COMMENT '学科名称（全局唯一）',
  `icon`        VARCHAR(50)     NOT NULL                COMMENT '学科图标（Emoji）',
  `description` VARCHAR(255)    NOT NULL                COMMENT '学科描述',
  `theme_color` VARCHAR(20)     NOT NULL DEFAULT '#000000' COMMENT '主题色（预置色板）',
  `sort_order`  INT             NOT NULL DEFAULT 0      COMMENT '排序号（越小越靠前）',
  `created_at`  DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间（UTC）',
  `updated_at`  DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间（UTC）',
  `delete_flag` TINYINT         NOT NULL DEFAULT 0      COMMENT '逻辑删除：0 未删除 / 1 已删除',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_subject_name` (`name`),
  KEY `idx_subject_sort` (`sort_order`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='学科表';

-- 2.2 阶段表
CREATE TABLE `stage` (
  `id`          BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  `subject_id`  BIGINT UNSIGNED NOT NULL                COMMENT '所属学科 → subject.id',
  `name`        VARCHAR(50)     NOT NULL                COMMENT '阶段名称',
  `icon`        VARCHAR(50)     NULL                    COMMENT '阶段图标（留空由前端用默认图标）',
  `sort_order`  INT             NOT NULL DEFAULT 0      COMMENT '排序号（越小越靠前）',
  `status`      TINYINT         NOT NULL DEFAULT 1      COMMENT '状态：1 启用 / 0 禁用',
  `created_at`  DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间（UTC）',
  `updated_at`  DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间（UTC）',
  `delete_flag` TINYINT         NOT NULL DEFAULT 0      COMMENT '逻辑删除：0 未删除 / 1 已删除',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_stage_subject_name` (`subject_id`, `name`),
  KEY `idx_stage_subject` (`subject_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='阶段表（挂载于学科下）';

-- 2.3 B 站课程库
CREATE TABLE `course` (
  `id`               BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  `name`             VARCHAR(100)    NOT NULL                COMMENT '课程名称',
  `cover_url`        VARCHAR(500)    NULL                    COMMENT '封面 URL（外链）',
  `duration_minutes` INT             NOT NULL DEFAULT 0      COMMENT '时长（分钟），展示转 小时:分钟',
  `source`           TINYINT         NOT NULL DEFAULT 1      COMMENT '课程来源：1 B站 / 2 其他',
  `link`             VARCHAR(500)    NULL                    COMMENT '课程播放链接',
  `bvid`             VARCHAR(20)     NULL                    COMMENT 'B 站 BV 号（全库唯一，非 B 站来源为空）',
  `subject_id`       BIGINT UNSIGNED NULL                    COMMENT '主学科 → subject.id；NULL=「其他学科」兜底（D3-1）',
  `sort_order`       INT             NULL                    COMMENT '导入批次展示排序号；NULL=非导入批次课程，排在导入批次之后',
  `created_at`       DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间（UTC）',
  `updated_at`       DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间（UTC）',
  `delete_flag`      TINYINT         NOT NULL DEFAULT 0      COMMENT '逻辑删除：0 未删除 / 1 已删除',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_course_bvid` (`bvid`),
  KEY `idx_course_subject` (`subject_id`),
  KEY `idx_course_source` (`source`),
  KEY `idx_course_sort` (`sort_order`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='B站课程库';

-- 2.4 课程-学科多学科关联表
CREATE TABLE `course_subject` (
  `id`          BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  `course_id`   BIGINT UNSIGNED NOT NULL                COMMENT '课程 → course.id',
  `subject_id`  BIGINT UNSIGNED NOT NULL                COMMENT '关联学科 → subject.id（主学科在 course.subject_id）',
  `created_at`  DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间（UTC）',
  `updated_at`  DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间（UTC）',
  `delete_flag` TINYINT         NOT NULL DEFAULT 0      COMMENT '逻辑删除：0 未删除 / 1 已删除',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_course_subject` (`course_id`, `subject_id`),
  KEY `idx_course_subject_subject` (`subject_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='课程-学科关联表（额外学科）';

-- 2.5 题库题目表
CREATE TABLE `question` (
  `id`            BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  `stage_id`      BIGINT UNSIGNED NOT NULL                COMMENT '所属阶段 → stage.id',
  `type`          TINYINT         NOT NULL                COMMENT '题型：1 单选 / 2 多选 / 3 判断 / 4 简答',
  `difficulty`    TINYINT         NOT NULL DEFAULT 2      COMMENT '难度：1 简单 / 2 中等 / 3 困难',
  `content`       TEXT            NOT NULL                COMMENT '题干',
  `answer`        TEXT            NULL                    COMMENT '判断/简答答案通道：判断存「正确/错误」，简答存参考答案（保留换行、可空），单选/多选为 NULL',
  `analysis`      TEXT            NULL                    COMMENT '答案解析',
  `tags`          VARCHAR(255)    NULL                    COMMENT '标签（逗号分隔，支持多标签）',
  `status`        TINYINT         NOT NULL DEFAULT 3      COMMENT '状态：1 已上架 / 2 已下架 / 3 待审核 / 4 草稿（预留不启用）/ 5 已驳回',
  `reject_reason` VARCHAR(255)    NULL                    COMMENT '驳回原因（审核不通过时写入，通过/重新提交时清空，D4-9）',
  `created_at`    DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间（UTC）',
  `updated_at`    DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间（UTC）',
  `delete_flag`   TINYINT         NOT NULL DEFAULT 0      COMMENT '逻辑删除：0 未删除 / 1 已删除',
  PRIMARY KEY (`id`),
  KEY `idx_question_stage` (`stage_id`),
  KEY `idx_question_status` (`status`),
  KEY `idx_question_type_difficulty` (`type`, `difficulty`),
  KEY `idx_question_created` (`created_at`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='题库题目表';

-- 2.6 题目选项表
CREATE TABLE `question_option` (
  `id`          BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  `question_id` BIGINT UNSIGNED NOT NULL                COMMENT '所属题目 → question.id',
  `option_key`  VARCHAR(4)      NOT NULL                COMMENT '选项标识：A~F（最多 6 项，从 A 起连续无空洞）',
  `option_text` VARCHAR(500)    NOT NULL                COMMENT '选项内容',
  `is_correct`  TINYINT         NOT NULL DEFAULT 0      COMMENT '是否正确项：1 是 / 0 否',
  `sort_order`  INT             NOT NULL DEFAULT 0      COMMENT '选项排序',
  `created_at`  DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间（UTC）',
  `updated_at`  DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间（UTC）',
  `delete_flag` TINYINT         NOT NULL DEFAULT 0      COMMENT '逻辑删除：0 未删除 / 1 已删除',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_question_option` (`question_id`, `option_key`),
  KEY `idx_question_option_qid` (`question_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='题目选项表（判断/简答无选项行）';

-- 2.7 面试题库表
CREATE TABLE `interview_question` (
  `id`               BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  `subject_id`       BIGINT UNSIGNED NOT NULL                COMMENT '所属学科 → subject.id',
  `content`          TEXT            NOT NULL                COMMENT '题干',
  `reference_answer` TEXT            NULL                    COMMENT '参考答案（可留空）',
  `topic`            VARCHAR(50)     NULL                    COMMENT '主题（自由文本，NULL=未分类，不比对词表）',
  `difficulty`       TINYINT         NOT NULL DEFAULT 2      COMMENT '难度：1 简单 / 2 中等 / 3 困难',
  `tags`             VARCHAR(255)    NULL                    COMMENT '标签（逗号分隔）',
  `source_type`      TINYINT         NOT NULL DEFAULT 2      COMMENT '来源：1 知识库文档解析（历史值）/ 2 手工录入 / 3 手动导入 Excel',
  `source_doc_name`  VARCHAR(255)    NULL                    COMMENT '来源文档名（Excel 场景为上传文件名，文件不入库）',
  `source_seq`       INT             NULL                    COMMENT '来源数据行序号（表头不计，从 1 开始）',
  `status`           TINYINT         NOT NULL DEFAULT 1      COMMENT '状态：1 已上架 / 2 已下架',
  `created_at`       DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间（UTC）',
  `updated_at`       DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间（UTC）',
  `delete_flag`      TINYINT         NOT NULL DEFAULT 0      COMMENT '逻辑删除：0 未删除 / 1 已删除',
  PRIMARY KEY (`id`),
  KEY `idx_interview_question_subject_status` (`subject_id`, `status`),
  KEY `idx_interview_question_topic` (`topic`),
  KEY `idx_interview_question_difficulty` (`difficulty`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='面试题库表';

-- 2.8 面试题主题词表（本轮结构保留，主题维护功能暂缓）
CREATE TABLE `interview_topic` (
  `id`          BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  `subject_id`  BIGINT UNSIGNED NULL                    COMMENT '所属学科 → subject.id；NULL=全局主题',
  `name`        VARCHAR(50)     NOT NULL                COMMENT '主题名称（同学科内唯一；全局主题名由应用层校验）',
  `sort_order`  INT             NOT NULL DEFAULT 0      COMMENT '排序号',
  `created_at`  DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间（UTC）',
  `updated_at`  DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间（UTC）',
  `delete_flag` TINYINT         NOT NULL DEFAULT 0      COMMENT '逻辑删除：0 未删除 / 1 已删除',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_interview_topic_subject_name` (`subject_id`, `name`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='面试题主题词表（D4-21 本轮搁置维护功能，表结构保留）';

-- 2.9 学习路线表
CREATE TABLE `learning_route` (
  `id`               BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  `name`             VARCHAR(100)    NOT NULL                COMMENT '路线名称',
  `subject_id`       BIGINT UNSIGNED NOT NULL                COMMENT '关联学科 → subject.id（单学科）',
  `status`           TINYINT         NOT NULL DEFAULT 1      COMMENT '状态：1 启用 / 0 禁用',
  `icon`             VARCHAR(50)     NULL                    COMMENT '路线图标（空值前端用学科图标兜底）',
  `target_education` VARCHAR(100)    NULL                    COMMENT '适合学历',
  `description`      TEXT            NULL                    COMMENT '路线描述',
  `created_at`       DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间（UTC）',
  `updated_at`       DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间（UTC）',
  `delete_flag`      TINYINT         NOT NULL DEFAULT 0      COMMENT '逻辑删除：0 未删除 / 1 已删除',
  PRIMARY KEY (`id`),
  KEY `idx_learning_route_subject` (`subject_id`),
  KEY `idx_learning_route_status` (`status`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='学习路线表';

-- 2.10 路线-课程关联表
CREATE TABLE `route_course` (
  `id`          BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  `route_id`    BIGINT UNSIGNED NOT NULL                COMMENT '学习路线 → learning_route.id',
  `course_id`   BIGINT UNSIGNED NOT NULL                COMMENT '课程 → course.id（可含跨学科补充课程）',
  `sort_order`  INT             NOT NULL DEFAULT 0      COMMENT '课程顺序（顺序即学习顺序）',
  `created_at`  DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间（UTC）',
  `updated_at`  DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间（UTC）',
  `delete_flag` TINYINT         NOT NULL DEFAULT 0      COMMENT '逻辑删除：0 未删除 / 1 已删除',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_route_course` (`route_id`, `course_id`),
  KEY `idx_route_course_course` (`course_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='路线-课程关联表';

-- 2.11 学员课程完成表
CREATE TABLE `route_course_completion` (
  `id`              BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  `student_id`      BIGINT UNSIGNED NOT NULL                COMMENT '学员 → student.id',
  `route_course_id` BIGINT UNSIGNED NOT NULL                COMMENT '路线课程 → route_course.id',
  `completed_at`    DATETIME        NOT NULL                COMMENT '完成时间（UTC）',
  `created_at`      DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间（UTC）',
  `updated_at`      DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间（UTC）',
  `delete_flag`     TINYINT         NOT NULL DEFAULT 0      COMMENT '逻辑删除：0 未删除 / 1 已删除',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_route_course_completion` (`student_id`, `route_course_id`),
  KEY `idx_route_course_completion_student` (`student_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='学员课程完成表（标记已学完）';

-- ============================================================
-- 3. 学习训练（study）
-- ============================================================

-- 3.1 刷题作答明细表
CREATE TABLE `practice_record` (
  `id`               BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  `student_id`       BIGINT UNSIGNED NOT NULL                COMMENT '学员 → student.id',
  `question_id`      BIGINT UNSIGNED NOT NULL                COMMENT '题目 → question.id',
  `mode`             TINYINT         NOT NULL DEFAULT 1      COMMENT '练习模式：1 顺序 / 2 随机 / 3 考试（限时交卷统一判分）',
  `is_correct`       TINYINT         NOT NULL DEFAULT 0      COMMENT '是否答对：1 对 / 0 错',
  `duration_seconds` INT             NULL                    COMMENT '该题作答时长（秒）',
  `practiced_at`     DATETIME        NOT NULL                COMMENT '作答时间（UTC）',
  `created_at`       DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间（UTC）',
  `updated_at`       DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间（UTC）',
  `delete_flag`      TINYINT         NOT NULL DEFAULT 0      COMMENT '逻辑删除：0 未删除 / 1 已删除',
  PRIMARY KEY (`id`),
  KEY `idx_practice_record_student_time` (`student_id`, `practiced_at`),
  KEY `idx_practice_record_student_question` (`student_id`, `question_id`),
  KEY `idx_practice_record_question` (`question_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='刷题作答明细表（学习统计事实来源）';

-- 3.2 错题本表
CREATE TABLE `wrong_question` (
  `id`              BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  `student_id`      BIGINT UNSIGNED NOT NULL                COMMENT '学员 → student.id',
  `question_id`     BIGINT UNSIGNED NOT NULL                COMMENT '题目 → question.id',
  `error_count`     INT             NOT NULL DEFAULT 1      COMMENT '错误次数（≥3 高频易错 / =2 多次错误 / <2 偶尔错误）',
  `corrected_count` INT             NOT NULL DEFAULT 0      COMMENT '已纠正次数（连续答对 +1，达 3 自动置已掌握）',
  `status`          TINYINT         NOT NULL DEFAULT 1      COMMENT '状态：1 待复习 / 2 已掌握',
  `last_wrong_at`   DATETIME        NULL                    COMMENT '最近答错时间（UTC，列表倒序）',
  `last_answer`     TEXT            NULL                    COMMENT '最近一次错误作答快照（D4-8，支撑「你的答案」）',
  `created_at`      DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间（UTC）',
  `updated_at`      DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间（UTC）',
  `delete_flag`     TINYINT         NOT NULL DEFAULT 0      COMMENT '逻辑删除：0 未删除 / 1 已删除',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_wrong_question` (`student_id`, `question_id`),
  KEY `idx_wrong_question_student_status` (`student_id`, `status`),
  KEY `idx_wrong_question_last_wrong` (`last_wrong_at`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='错题本表（每人每题一行）';

-- ============================================================
-- 4. AI 面试（interview）
-- ============================================================

-- 4.1 面试记录表
CREATE TABLE `interview_record` (
  `id`             BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  `student_id`     BIGINT UNSIGNED NOT NULL                COMMENT '学员 → student.id',
  `subject_id`     BIGINT UNSIGNED NOT NULL                COMMENT '面试学科 → subject.id',
  `difficulty`     TINYINT         NOT NULL                COMMENT '难度：1 简单 / 2 中等 / 3 困难',
  `question_count` INT             NOT NULL                COMMENT '题数（3/5/8/10/15）',
  `overall_score`  DECIMAL(3,1)    NULL                    COMMENT '综合评分（0.0-10.0 平均分）',
  `total_duration` INT             NULL                    COMMENT '累计时长（秒）',
  `started_at`     DATETIME        NOT NULL                COMMENT '开始时间（UTC）',
  `completed_at`   DATETIME        NOT NULL                COMMENT '结束时间（UTC）',
  `created_at`     DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间（UTC）',
  `updated_at`     DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间（UTC）',
  `delete_flag`    TINYINT         NOT NULL DEFAULT 0      COMMENT '逻辑删除：0 未删除 / 1 已删除',
  PRIMARY KEY (`id`),
  KEY `idx_interview_record_student_time` (`student_id`, `created_at`),
  KEY `idx_interview_record_subject` (`subject_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='AI 面试记录表（仅完成会话落库，D16）';

-- 4.2 面试逐题评分表
CREATE TABLE `interview_question_score` (
  `id`                  BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  `interview_record_id` BIGINT UNSIGNED NOT NULL                COMMENT '面试记录 → interview_record.id',
  `question_order`      INT             NOT NULL                COMMENT '第 N 题（从 1 起）',
  `question_id`         BIGINT UNSIGNED NULL                    COMMENT '面试题 → interview_question.id；NULL=AI 快照题',
  `question_text`       TEXT            NOT NULL                COMMENT '题干快照（回放展示，不受原题修改影响）',
  `student_answer`      TEXT            NULL                    COMMENT '学员作答（未作答为 NULL）',
  `score`               DECIMAL(3,1)    NOT NULL                COMMENT '本题得分（0.0-10.0）',
  `ai_feedback`         TEXT            NULL                    COMMENT 'AI 评分理由/反馈',
  `created_at`          DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间（UTC）',
  `updated_at`          DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间（UTC）',
  `delete_flag`         TINYINT         NOT NULL DEFAULT 0      COMMENT '逻辑删除：0 未删除 / 1 已删除',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_interview_score_record_order` (`interview_record_id`, `question_order`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='面试逐题评分表（含题干快照）';

-- 4.3 面试报告表（1:1）
CREATE TABLE `interview_report` (
  `id`                    BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  `interview_record_id`   BIGINT UNSIGNED NOT NULL                COMMENT '面试记录 → interview_record.id（1:1）',
  `radar_json`            TEXT            NULL                    COMMENT '6 维能力分析（JSON）',
  `strengths`             TEXT            NULL                    COMMENT '优点列表（JSON 数组文本）',
  `weaknesses`            TEXT            NULL                    COMMENT '待提升列表（JSON 数组文本）',
  `suggestions`           TEXT            NULL                    COMMENT '改进建议列表（JSON 数组文本）',
  `improvement_cards_json` TEXT           NULL                    COMMENT '3 张能力提升卡（JSON）',
  `created_at`            DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间（UTC）',
  `updated_at`            DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间（UTC）',
  `delete_flag`           TINYINT         NOT NULL DEFAULT 0      COMMENT '逻辑删除：0 未删除 / 1 已删除',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_interview_report_record` (`interview_record_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='面试报告表';

-- ============================================================
-- 5. 系统管理（system）
-- ============================================================

-- 5.1 后台用户表
CREATE TABLE `admin_user` (
  `id`            BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  `username`      VARCHAR(50)     NOT NULL                COMMENT '用户名（登录账号）',
  `password_hash` VARCHAR(100)    NOT NULL                COMMENT '密码哈希（BCrypt）',
  `mobile`        VARCHAR(11)     NULL                    COMMENT '手机号（常规用户必填由应用层校验；内置超管部署时配置）',
  `email`         VARCHAR(100)    NULL                    COMMENT '邮箱（选填）',
  `role_id`       BIGINT UNSIGNED NOT NULL                COMMENT '角色 → role.id（单角色）',
  `status`        TINYINT         NOT NULL DEFAULT 1      COMMENT '状态：1 已启用 / 0 已禁用',
  `is_builtin`    TINYINT         NOT NULL DEFAULT 0      COMMENT '是否内置账号：1 是（超级管理员）/ 0 否',
  `last_login_at` DATETIME        NULL                    COMMENT '最后登录时间（UTC）',
  `created_at`    DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间（UTC）',
  `updated_at`    DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间（UTC）',
  `delete_flag`   TINYINT         NOT NULL DEFAULT 0      COMMENT '逻辑删除：0 未删除 / 1 已删除',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_admin_user_username` (`username`),
  UNIQUE KEY `uk_admin_user_mobile` (`mobile`),
  KEY `idx_admin_user_role` (`role_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='后台用户表';

-- 5.2 角色表
CREATE TABLE `role` (
  `id`          BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  `name`        VARCHAR(50)     NOT NULL                COMMENT '角色名称',
  `code`        VARCHAR(50)     NOT NULL                COMMENT '角色编码（唯一）',
  `description` VARCHAR(255)    NULL                    COMMENT '角色描述',
  `created_at`  DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间（UTC）',
  `updated_at`  DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间（UTC）',
  `delete_flag` TINYINT         NOT NULL DEFAULT 0      COMMENT '逻辑删除：0 未删除 / 1 已删除',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_role_code` (`code`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='后台角色表';

-- 5.3 权限表（权限树：9 个组节点 + 33 个操作点）
CREATE TABLE `permission` (
  `id`          BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  `parent_id`   BIGINT UNSIGNED NULL                    COMMENT '父节点 → permission.id；NULL=组节点',
  `name`        VARCHAR(50)     NOT NULL                COMMENT '组名 / 权限点名称',
  `code`        VARCHAR(100)    NOT NULL                COMMENT '权限编码（如 question:view）',
  `type`        TINYINT         NOT NULL                COMMENT '类型：1 组（菜单级）/ 2 操作点',
  `sort_order`  INT             NOT NULL DEFAULT 0      COMMENT '排序号',
  `created_at`  DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间（UTC）',
  `updated_at`  DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间（UTC）',
  `delete_flag` TINYINT         NOT NULL DEFAULT 0      COMMENT '逻辑删除：0 未删除 / 1 已删除',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_permission_code` (`code`),
  KEY `idx_permission_parent` (`parent_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='权限表（两级权限树）';

-- 5.4 角色-权限关联表（无 delete_flag，保存时全量覆盖）
CREATE TABLE `role_permission` (
  `id`            BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  `role_id`       BIGINT UNSIGNED NOT NULL                COMMENT '角色 → role.id',
  `permission_id` BIGINT UNSIGNED NOT NULL                COMMENT '权限 → permission.id',
  `created_at`    DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间（UTC）',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_role_permission` (`role_id`, `permission_id`),
  KEY `idx_role_permission_permission` (`permission_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='角色-权限关联表（物理覆盖式授权）';

-- 5.5 操作日志表（审计，无 delete_flag）
CREATE TABLE `operation_log` (
  `id`          BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  `user_id`     BIGINT UNSIGNED NOT NULL                COMMENT '操作人 → admin_user.id',
  `username`    VARCHAR(50)     NOT NULL                COMMENT '操作人用户名快照',
  `action`      VARCHAR(50)     NOT NULL                COMMENT '操作类型：登录/登出/新增/修改/删除/禁用启用/导出/其他',
  `target_type` VARCHAR(50)     NOT NULL                COMMENT '操作对象类型（中文枚举：后台用户/角色/权限/系统设置/操作日志/登录会话/学科/阶段/课程/学习路线/题目/面试题/学员等）',
  `target_name` VARCHAR(255)    NOT NULL                COMMENT '操作对象描述',
  `ip`          VARCHAR(64)     NOT NULL                COMMENT 'IP 地址',
  `created_at`  DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '操作时间（UTC）',
  PRIMARY KEY (`id`),
  KEY `idx_operation_log_user` (`user_id`),
  KEY `idx_operation_log_time` (`created_at`),
  KEY `idx_operation_log_action` (`action`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='操作日志表（审计，清空=物理删除）';

-- 5.6 系统设置表（key-value，无 delete_flag）
CREATE TABLE `system_setting` (
  `id`           BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  `config_key`   VARCHAR(50)     NOT NULL                COMMENT '配置键',
  `config_value` TEXT            NULL                    COMMENT '配置值（文本/JSON）',
  `remark`       VARCHAR(255)    NULL                    COMMENT '说明',
  `created_at`   DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间（UTC）',
  `updated_at`   DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间（UTC）',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_system_setting_key` (`config_key`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='系统设置表（key-value）';

-- ============================================================
-- 6. 种子数据
-- ============================================================

-- 6.1 学科（8 个 AI 学科；名称/图标/描述/主题色/排序与原型一致）
INSERT INTO `subject` (`id`, `name`, `icon`, `description`, `theme_color`, `sort_order`) VALUES
(1, 'AI应用与智能体开发',   '🤖', 'AI应用开发、RAG检索增强、Agent智能体、MCP协议、后端工程', '#667eea', 1),
(2, 'AI大模型开发',         '🧠', '大模型微调与部署、机器学习、深度学习、NLP/CV',             '#ff758c', 2),
(3, 'AI具身智能机器人开发', '🦾', '具身智能、机器人控制、传感器融合、仿真环境',               '#fa709a', 3),
(4, 'AI嵌入式_机器人开发',  '🔩', '嵌入式Linux、ROS机器人、边缘AI部署、ARM架构',              '#43e97b', 4),
(5, 'AI测试',               '🧪', 'AI驱动测试、自动化测试、性能与安全测试、智能断言',         '#20c997', 5),
(6, 'AI运维',               '🔧', '云原生、容器化、CI/CD、AIops智能运维、监控告警',           '#4facfe', 6),
(7, 'AI视觉设计',           '🎨', 'AI辅助UI设计、AIGC视觉创作、前端工程化',                   '#a18cd1', 7),
(8, 'AI视频与短剧创作',     '🎬', 'AI视频生成、短剧制作、AIGC内容创作、数字人',               '#f093fb', 8);

-- 6.2 后台角色（超级管理员为内置唯一账号）
INSERT INTO `role` (`id`, `name`, `code`, `description`) VALUES
(1, '超级管理员', 'super_admin',      '拥有全部权限，含系统管理'),
(2, '内容审核',   'content_reviewer', '只把关不生产：查看全部内容并审核题目，无新增/编辑/删除/导入导出权限'),
(3, '运营人员',   'operator',         '除系统管理、用户管理外的全部操作，含内容维护与学员管理，不具备审核权限');

-- 6.3 权限树（9 个组节点 + 33 个操作点；id 号不重排、不复用）
-- 组节点（type=1）
INSERT INTO `permission` (`id`, `parent_id`, `name`, `code`, `type`, `sort_order`) VALUES
(1, NULL, '题库管理',   'question',      1, 1),
(2, NULL, '面试题库',   'interviewbank', 1, 2),
(3, NULL, '用户管理',   'user',          1, 3),
(4, NULL, '学习路线',   'route',         1, 4),
(5, NULL, '学员管理',   'student',       1, 5),
(6, NULL, '学科管理',   'subject',       1, 6),
(7, NULL, '课程库',     'course',        1, 7),
(8, NULL, '系统管理',   'system',        1, 9),
(9, NULL, '数据看板',   'dashboard',     1, 8);

-- 操作点（type=2）
INSERT INTO `permission` (`id`, `parent_id`, `name`, `code`, `type`, `sort_order`) VALUES
-- 题库管理
(11, 1, '查看',     'question:view',       2, 1),
(12, 1, '新增',     'question:add',        2, 2),
(13, 1, '编辑',     'question:edit',       2, 3),
(14, 1, '删除',     'question:delete',     2, 4),
(15, 1, '导入',     'question:import',     2, 5),
(16, 1, '导出',     'question:export',     2, 6),
(17, 1, '审核',     'question:audit',      2, 7),
-- 面试题库（id 22 已删除，不复用、不重排）
(21, 2, '查看',     'interviewbank:view',        2, 1),
(23, 2, '编辑',     'interviewbank:edit',        2, 2),
(24, 2, '删除',     'interviewbank:delete',      2, 3),
(25, 2, '检索测试', 'interviewbank:search_test', 2, 4),
-- 用户管理
(31, 3, '查看',     'user:view',    2, 1),
(32, 3, '新增',     'user:add',     2, 2),
(33, 3, '编辑',     'user:edit',    2, 3),
(34, 3, '禁用',     'user:disable', 2, 4),
-- 学习路线
(41, 4, '查看',     'route:view',   2, 1),
(42, 4, '新增',     'route:add',    2, 2),
(43, 4, '编辑',     'route:edit',   2, 3),
(44, 4, '删除',     'route:delete', 2, 4),
-- 学员管理
(51, 5, '查看',     'student:view',   2, 1),
(52, 5, '编辑',     'student:edit',   2, 2),
(53, 5, '删除',     'student:delete', 2, 3),
-- 系统管理
(61, 8, '日志查看', 'system:log_view', 2, 1),
(62, 8, '系统设置', 'system:setting',  2, 2),
-- 学科管理
(71, 6, '查看',     'subject:view',   2, 1),
(72, 6, '新增',     'subject:add',    2, 2),
(73, 6, '编辑',     'subject:edit',   2, 3),
(74, 6, '删除',     'subject:delete', 2, 4),
-- 课程库
(75, 7, '查看',     'course:view',   2, 1),
(76, 7, '新增',     'course:add',    2, 2),
(77, 7, '编辑',     'course:edit',   2, 3),
(78, 7, '删除',     'course:delete', 2, 4),
-- 数据看板
(79, 9, '查看',     'dashboard:view', 2, 1);

-- 6.4 角色-权限关联
-- 超级管理员：全部 9 组 + 33 项
INSERT INTO `role_permission` (`role_id`, `permission_id`)
SELECT 1, `id` FROM `permission`;

-- 内容审核：内容模块只读 + 题库审核 + 看板只读（按 03 §7 收紧，用户确认 13 行）
INSERT INTO `role_permission` (`role_id`, `permission_id`)
SELECT 2, `id` FROM `permission`
WHERE `code` IN (
  'subject:view', 'course:view', 'question:view', 'question:audit',
  'interviewbank:view', 'route:view', 'dashboard:view',
  'subject', 'course', 'question', 'interviewbank', 'route', 'dashboard'
);

-- 运营人员：除系统管理、用户管理、题目审核外的全部（含其余组节点）
INSERT INTO `role_permission` (`role_id`, `permission_id`)
SELECT 3, `id` FROM `permission`
WHERE `code` NOT LIKE 'system:%'
  AND `code` <> 'system'
  AND `code` NOT LIKE 'user:%'
  AND `code` <> 'user'
  AND `code` <> 'question:audit';

-- 6.5 系统设置（4 项；空值统一 NULL）
INSERT INTO `system_setting` (`config_key`, `config_value`, `remark`) VALUES
('site_name',        '云枢智学', '平台名称'),
('site_description', NULL,       '平台描述'),
('logo_url',         NULL,       '平台 Logo URL'),
('default_avatar',   NULL,       '默认头像 URL');

-- 6.6 内置超级管理员（占位哈希非法 BCrypt，部署时由 BuiltinAdminInitializer 按 app.default-password 重置）
INSERT INTO `admin_user` (`id`, `username`, `password_hash`, `mobile`, `email`, `role_id`, `status`, `is_builtin`) VALUES
(1, 'admin', '__PLACEHOLDER_NOT_INITIALIZED__', NULL, NULL, 1, 1, 1);

-- ============================================================
-- 7. 脚本结束
-- ============================================================
