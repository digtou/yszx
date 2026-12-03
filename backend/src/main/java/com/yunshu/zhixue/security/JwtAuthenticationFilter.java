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
import org.springframework.security.web.context.RequestAttributeSecurityContextRepository;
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

    /**
     * 认证上下文写入请求属性：SSE 等异步派发（P-I03）二次进入过滤链时，
     * 本过滤器不重复执行，由 SecurityContextHolderFilter 按该属性重装上下文，
     * 避免 async dispatch 阶段鉴权丢失（AccessDenied / 流中断）。
     */
    private final RequestAttributeSecurityContextRepository asyncContextRepository =
            new RequestAttributeSecurityContextRepository();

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
            authenticate(header.substring(SecurityConstants.BEARER_PREFIX.length()), request, response);
        }
        filterChain.doFilter(request, response);
    }

    private void authenticate(String token, HttpServletRequest request, HttpServletResponse response) {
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
            // 异步派发可重装：保存到请求属性（与 SecurityContextHolderFilter 默认仓库同键）
            asyncContextRepository.saveContext(SecurityContextHolder.getContext(), request, response);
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