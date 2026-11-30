package com.yunshu.zhixue.security;

import com.yunshu.zhixue.common.constant.RedisKeys;
import io.jsonwebtoken.JwtException;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.HttpHeaders;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.List;
import java.util.Optional;

/**
 * 双端 JWT 认证过滤器（04 §2.2 / §2.8）。
 *
 * <p>流程：取 {@code Authorization: Bearer <token>} → 校验签名/issuer/aud/类型 →
 * 检查黑名单 → 按 {@code sub} 回查账号状态与权限（X9）→ 写入 SecurityContext。
 * 任何环节失败都<strong>不抛异常</strong>，交由后续鉴权入口返回 401（10001）。
 */
@Slf4j
public class JwtAuthenticationFilter extends OncePerRequestFilter {

    private final String aud;
    private final JwtTokenProvider tokenProvider;
    private final StringRedisTemplate redisTemplate;
    private final AccountLoader accountLoader;

    public JwtAuthenticationFilter(String aud, JwtTokenProvider tokenProvider,
                                   StringRedisTemplate redisTemplate, AccountLoader accountLoader) {
        this.aud = aud;
        this.tokenProvider = tokenProvider;
        this.redisTemplate = redisTemplate;
        this.accountLoader = accountLoader;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {
        String header = request.getHeader(HttpHeaders.AUTHORIZATION);
        if (header != null && header.startsWith(SecurityConstants.BEARER_PREFIX)) {
            authenticate(header.substring(SecurityConstants.BEARER_PREFIX.length()));
        }
        filterChain.doFilter(request, response);
    }

    private void authenticate(String token) {
        try {
            JwtTokenProvider.TokenPayload payload = tokenProvider.parse(token, aud, false);
            if (isBlacklisted(payload.jti())) {
                return;
            }
            Optional<LoginUser> loginUser = accountLoader.load(payload.userId());
            if (loginUser.isEmpty()) {
                // 账号已删除或已禁用：不建立认证上下文，后续返回 401/403
                return;
            }
            LoginUser user = loginUser.get();
            List<SimpleGrantedAuthority> authorities = user.getPermissions().stream()
                    .map(SimpleGrantedAuthority::new)
                    .toList();
            UsernamePasswordAuthenticationToken authentication =
                    new UsernamePasswordAuthenticationToken(user, null, authorities);
            SecurityContextHolder.getContext().setAuthentication(authentication);
        } catch (JwtException | IllegalArgumentException e) {
            log.debug("JWT 校验失败 aud={} reason={}", aud, e.getMessage());
        }
    }

    private boolean isBlacklisted(String jti) {
        if (jti == null) {
            return false;
        }
        return Boolean.TRUE.equals(redisTemplate.hasKey(RedisKeys.TOKEN_BLACKLIST + jti));
    }
}