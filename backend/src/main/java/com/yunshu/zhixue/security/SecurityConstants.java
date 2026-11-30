package com.yunshu.zhixue.security;

/**
 * 安全相关常量（04 §2.1 / §2.8）。
 */
public final class SecurityConstants {

    private SecurityConstants() {
    }

    /** 学员端过滤链标识 */
    public static final String AUD_PORTAL = "portal";
    /** 管理端过滤链标识 */
    public static final String AUD_ADMIN = "admin";

    /** 角色编码：超级管理员（schema.sql 种子为小写，D4 X1 修正项） */
    public static final String ROLE_SUPER_ADMIN = "super_admin";

    /** 请求头 */
    public static final String HEADER_AUTHORIZATION = "Authorization";
    public static final String HEADER_REFRESH_TOKEN = "X-Refresh-Token";
    public static final String BEARER_PREFIX = "Bearer ";
    /** 幂等键请求头（04 §2.13） */
    public static final String HEADER_IDEMPOTENCY_KEY = "Idempotency-Key";

    /** 两端接口前缀（D20 同域分区） */
    public static final String PORTAL_API_PREFIX = "/api/portal";
    public static final String ADMIN_API_PREFIX = "/api/admin";

    /**
     * 学员端匿名可访问路径（04 §2.8、D4-23）。
     * 其余学员端接口需登录。
     */
    public static final String[] PORTAL_PERMIT_ALL = {
            "/api/portal/v1/auth/**",
            "/api/portal/v1/settings",
            "/api/portal/v1/home/platform-stats",
            "/api/portal/v1/home/hot-stages",
            "/api/portal/v1/subjects",
            "/api/portal/v1/subjects/*/stages",
            "/api/portal/v1/questions",
            "/api/portal/v1/questions/*",
            "/api/portal/v1/health"
    };

    /**
     * 管理端匿名可访问路径：仅登录接口与健康检查。
     */
    public static final String[] ADMIN_PERMIT_ALL = {
            "/api/admin/v1/auth/login",
            "/api/admin/v1/auth/refresh",
            "/api/admin/v1/health"
    };

    /** 双方共用放行：接口文档与错误页 */
    public static final String[] COMMON_PERMIT_ALL = {
            "/v3/api-docs/**",
            "/swagger-ui/**",
            "/swagger-ui.html",
            "/error"
    };
}