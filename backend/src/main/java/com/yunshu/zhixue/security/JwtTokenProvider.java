package com.yunshu.zhixue.security;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Date;
import java.util.UUID;

/**
 * JWT 签发与解析（04 §2.2）。
 *
 * <p>双端各自使用独立密钥与 issuer：学员端令牌无法用于管理端接口，反之亦然。
 * 令牌仅携带 {@code sub} / {@code aud} / {@code account} / {@code jti}，不写角色与权限码（X9）。
 */
@Component
@RequiredArgsConstructor
public class JwtTokenProvider {

    private final JwtProperties jwtProperties;

    /** 签发端对应的访问/刷新令牌对 */
    public record TokenPair(String accessToken, String refreshToken, long accessExpiresIn,
                            long refreshExpiresIn) {
    }

    /** 解析结果 */
    public record TokenPayload(Long userId, String aud, String account, String jti, boolean refresh) {
    }

    public TokenPair issue(String aud, Long userId, String account) {
        JwtProperties.Token cfg = configOf(aud);
        Instant now = Instant.now();
        String accessToken = build(cfg, aud, userId, account, now, cfg.getAccessTtlSeconds(), false);
        String refreshToken = build(cfg, aud, userId, account, now, cfg.getRefreshTtlSeconds(), true);
        return new TokenPair(accessToken, refreshToken, cfg.getAccessTtlSeconds(), cfg.getRefreshTtlSeconds());
    }

    /**
     * 解析并校验令牌。
     *
     * @param aud            期望的端标识（不匹配即视为非法令牌）
     * @param expectedRefresh true = 只接受刷新令牌，false = 只接受访问令牌
     */
    public TokenPayload parse(String token, String aud, boolean expectedRefresh) {
        JwtProperties.Token cfg = configOf(aud);
        Claims claims = Jwts.parser()
                .verifyWith(secretKey(cfg))
                .requireIssuer(cfg.getIssuer())
                .requireAudience(aud)
                .build()
                .parseSignedClaims(token)
                .getPayload();

        boolean refresh = Boolean.TRUE.equals(claims.get("refresh", Boolean.class));
        if (refresh != expectedRefresh) {
            throw new JwtException("令牌类型不匹配");
        }
        return new TokenPayload(
                Long.valueOf(claims.getSubject()),
                claims.getAudience().iterator().next(),
                claims.get("account", String.class),
                claims.getId(),
                refresh);
    }

    private String build(JwtProperties.Token cfg, String aud, Long userId, String account,
                         Instant now, long ttlSeconds, boolean refresh) {
        return Jwts.builder()
                .subject(String.valueOf(userId))
                .audience().add(aud).and()
                .issuer(cfg.getIssuer())
                .id(UUID.randomUUID().toString())
                .claim("account", account)
                .claim("refresh", refresh)
                .issuedAt(Date.from(now))
                .expiration(Date.from(now.plusSeconds(ttlSeconds)))
                .signWith(secretKey(cfg))
                .compact();
    }

    private SecretKey secretKey(JwtProperties.Token cfg) {
        return Keys.hmacShaKeyFor(cfg.getSecret().getBytes(StandardCharsets.UTF_8));
    }

    private JwtProperties.Token configOf(String aud) {
        return switch (aud) {
            case SecurityConstants.AUD_PORTAL -> jwtProperties.getPortal();
            case SecurityConstants.AUD_ADMIN -> jwtProperties.getAdmin();
            default -> throw new IllegalArgumentException("未知端标识: " + aud);
        };
    }
}