package com.yunshu.zhixue.common.constant;

/**
 * Redis Key 统一命名（04 §2.12 / §2.13）。
 *
 * <p>全部 Key 集中定义，避免散落在各模块导致拼写漂移。
 */
public final class RedisKeys {

    private RedisKeys() {
    }

    // ---------- 令牌与会话 ----------
    /** 登出/改密后的访问令牌黑名单，TTL 至令牌过期 */
    public static final String TOKEN_BLACKLIST = "token:blacklist:";
    /** 幂等键，按端 + 用户隔离（04 §2.13） */
    public static final String IDEMPOTENCY = "idempotency:";

    // ---------- 验证码与频控（04 §2.12） ----------
    /** 验证码正文：sms:code:{type}:{mobile} */
    public static final String SMS_CODE = "sms:code:";
    /** 发送冷却：sms:cooldown:{mobile} */
    public static final String SMS_COOLDOWN = "sms:cooldown:";
    /** 每日发送上限：sms:daycount:{mobile} */
    public static final String SMS_DAY_COUNT = "sms:daycount:";
    /** 校验失败计数：sms:fail:{type}:{mobile} */
    public static final String SMS_FAIL = "sms:fail:";
    /** 登录失败锁定：login:fail:{aud}:{account}（两端隔离） */
    public static final String LOGIN_FAIL = "login:fail:";
    /** 通用接口频控：rate:{api}:{ip|account} */
    public static final String RATE_LIMIT = "rate:";

    // ---------- AI 面试 ----------
    /** 当日配额：interview:quota:{studentId}:{yyyymmdd} */
    public static final String INTERVIEW_QUOTA = "interview:quota:";
    /** 会话暂存：interview:temp:{sessionId} */
    public static final String INTERVIEW_TEMP = "interview:temp:";

    // ---------- 导入预览 ----------
    /** 导入预览 token（键含管理员 id，TTL 30 分钟） */
    public static final String IMPORT_PREVIEW = "import:preview:";

    // ---------- 看板缓存（02 D22） ----------
    /** 看板指标与趋势缓存，TTL 5 分钟；最近活动不缓存 */
    public static final String DASHBOARD_CACHE = "dashboard:";
}