package com.yunshu.zhixue.common.constant;

/**
 * 跨模块业务常量（02 D13：阈值类参数为固定常量，不做后台可配置）。
 *
 * <p>依据需求 §5 关键枚举与阈值汇总、04 §2.4 分页约定。
 */
public final class AppConstants {

    private AppConstants() {
    }

    // ---------- 分页（04 §2.4） ----------
    public static final long DEFAULT_PAGE = 1L;
    public static final long DEFAULT_PAGE_SIZE = 10L;
    public static final long MAX_PAGE_SIZE = 100L;

    // ---------- 账号与会话 ----------
    /** 密码长度 6~20 位（需求 §3.2） */
    public static final int PASSWORD_MIN_LENGTH = 6;
    public static final int PASSWORD_MAX_LENGTH = 20;
    /** 登录连续失败 5 次锁定 5 分钟（需求 §3.2、02 D18） */
    public static final int LOGIN_FAIL_THRESHOLD = 5;
    public static final long LOGIN_LOCK_MINUTES = 5L;
    /** 验证码 6 位、有效期 5 分钟、60 秒冷却、每日上限 10 次（02 D18） */
    public static final int SMS_CODE_LENGTH = 6;
    public static final long SMS_CODE_TTL_MINUTES = 5L;
    public static final long SMS_COOLDOWN_SECONDS = 60L;
    public static final int SMS_DAILY_LIMIT = 10;
    public static final int SMS_VERIFY_FAIL_THRESHOLD = 5;
    /** 手机号正则（04 §2.6） */
    public static final String MOBILE_REGEX = "^1[3-9]\\d{9}$";

    // ---------- AI 面试（需求 §3.8、02 D13） ----------
    /** 每日 AI 面试配额 5 次，按 Asia/Shanghai 自然日重置（D17） */
    public static final int INTERVIEW_DAILY_QUOTA = 5;
    /** 默认题量 10，可选 3/5/8/10/15 */
    public static final int INTERVIEW_DEFAULT_QUESTION_COUNT = 10;
    public static final int[] INTERVIEW_QUESTION_COUNT_OPTIONS = {3, 5, 8, 10, 15};
    /** 单题作答超时固定 5 分钟，不可配置 */
    public static final int INTERVIEW_ANSWER_TIMEOUT_MINUTES = 5;
    /** 面试会话题目快照与评分暂存 TTL 24 小时（04 §2.13） */
    public static final long INTERVIEW_TEMP_TTL_HOURS = 24L;

    // ---------- 刷题与错题（需求 §3.5/§3.6） ----------
    /** 简答 AI 批改通过阈值 ≥6 分（满分 10） */
    public static final int SHORT_ANSWER_PASS_SCORE = 6;
    /** 错题连续答对 3 次自动标记已掌握 */
    public static final int WRONG_QUESTION_MASTER_THRESHOLD = 3;
    /** 单次练习组卷题量上限 50（04 P-P01） */
    public static final int PRACTICE_MAX_QUESTION_COUNT = 50;

    // ---------- 文件上传（04 §2.10） ----------
    public static final long MAX_IMAGE_SIZE_BYTES = 5L * 1024 * 1024;
    public static final int MAX_IMAGE_DIMENSION = 1024;

    // ---------- Excel 导入导出上限（04 §5.4/§5.5/§5.6/§5.8） ----------
    public static final int COURSE_IMPORT_MAX_ROWS = 2000;
    public static final int QUESTION_IMPORT_MAX_ROWS = 500;
    public static final int INTERVIEW_QUESTION_IMPORT_MAX_ROWS = 500;
    public static final long EXCEL_MAX_FILE_SIZE_BYTES = 5L * 1024 * 1024;
    public static final int QUESTION_EXPORT_MAX_ROWS = 10000;
    /** 同步导出单次上限（A-U08 学员导出；A-Q15/A-G03 同口径，04 §7.3） */
    public static final int EXPORT_MAX_ROWS = 10000;

    // ---------- 时区（02 D17） ----------
    /** 展示层与配额日界时区 */
    public static final String ZONE_ASIA_SHANGHAI = "Asia/Shanghai";
}