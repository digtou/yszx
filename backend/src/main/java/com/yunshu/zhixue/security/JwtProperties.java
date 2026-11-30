package com.yunshu.zhixue.security;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * JWT 配置（04 §2.2）。
 *
 * <p>两端使用<strong>独立密钥与独立签发者</strong>，令牌互不通用（02 D7/D12/D13）。
 * 密钥只从环境变量注入，不得写入代码或数据库（02 §4.7「密钥不落库」）。
 */
@Data
@ConfigurationProperties(prefix = "app.jwt")
public class JwtProperties {

    /** 学员端令牌配置 */
    private Token portal = new Token();
    /** 管理端令牌配置 */
    private Token admin = new Token();

    @Data
    public static class Token {
        /** 签名密钥（HS256 要求 ≥32 字节）；生产由环境变量 APP_JWT_PORTAL_SECRET / APP_JWT_ADMIN_SECRET 注入 */
        private String secret;
        /** 签发者标识，用于双端隔离校验 */
        private String issuer;
        /** 访问令牌有效期（秒），默认 2 小时 */
        private long accessTtlSeconds = 7200L;
        /** 刷新令牌有效期（秒），默认 14 天 */
        private long refreshTtlSeconds = 1209600L;
    }
}