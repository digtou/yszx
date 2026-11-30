package com.yunshu.zhixue.config;

import com.yunshu.zhixue.security.AccountLoader;
import com.yunshu.zhixue.security.JwtAuthenticationFilter;
import com.yunshu.zhixue.security.JwtProperties;
import com.yunshu.zhixue.security.JwtTokenProvider;
import com.yunshu.zhixue.security.RestAuthEntryPoint;
import com.yunshu.zhixue.security.SecurityConstants;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

import java.util.List;
import java.util.Optional;

/**
 * 双端独立过滤链（02 D7/D12/D13，04 §2.1/§2.8）。
 *
 * <p>学员端链仅处理 {@code /api/portal/**}，管理端链仅处理 {@code /api/admin/**}；
 * 两端令牌使用不同密钥与 issuer，互不通用；会话无状态（不使用 Session）。
 *
 * <p>账号状态与权限装载通过 {@link AccountLoader} 扩展点完成（04 X9），
 * 实现由 {@code modules/auth} 提供；未提供实现时任何令牌都不通过认证，
 * 保证骨架阶段可启动、业务落地后自动生效。
 */
@Configuration
@EnableConfigurationProperties(JwtProperties.class)
public class SecurityConfig {

    private final JwtTokenProvider jwtTokenProvider;
    private final StringRedisTemplate redisTemplate;
    private final RestAuthEntryPoint restAuthEntryPoint;
    private final ObjectProvider<AccountLoader> accountLoaders;

    public SecurityConfig(JwtTokenProvider jwtTokenProvider,
                          StringRedisTemplate redisTemplate,
                          RestAuthEntryPoint restAuthEntryPoint,
                          ObjectProvider<AccountLoader> accountLoaders) {
        this.jwtTokenProvider = jwtTokenProvider;
        this.redisTemplate = redisTemplate;
        this.restAuthEntryPoint = restAuthEntryPoint;
        this.accountLoaders = accountLoaders;
    }

    /** 管理端过滤链：路径更具体，优先级高于学员端链 */
    @Bean
    @Order(1)
    public SecurityFilterChain adminSecurityFilterChain(HttpSecurity http) throws Exception {
        return build(http, SecurityConstants.AUD_ADMIN, SecurityConstants.ADMIN_API_PREFIX,
                SecurityConstants.ADMIN_PERMIT_ALL);
    }

    /** 学员端过滤链 */
    @Bean
    @Order(2)
    public SecurityFilterChain portalSecurityFilterChain(HttpSecurity http) throws Exception {
        return build(http, SecurityConstants.AUD_PORTAL, SecurityConstants.PORTAL_API_PREFIX,
                SecurityConstants.PORTAL_PERMIT_ALL);
    }

    private SecurityFilterChain build(HttpSecurity http, String aud, String basePath,
                                      String[] permitAll) throws Exception {
        return http
                .securityMatcher(basePath + "/**")
                .csrf(AbstractHttpConfigurer::disable)
                .cors(cors -> cors.configurationSource(corsConfigurationSource()))
                .formLogin(AbstractHttpConfigurer::disable)
                .httpBasic(AbstractHttpConfigurer::disable)
                .logout(AbstractHttpConfigurer::disable)
                .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers(SecurityConstants.COMMON_PERMIT_ALL).permitAll()
                        .requestMatchers(HttpMethod.OPTIONS, "/**").permitAll()
                        .requestMatchers(permitAll).permitAll()
                        .anyRequest().authenticated())
                .exceptionHandling(e -> e
                        .authenticationEntryPoint(restAuthEntryPoint)
                        .accessDeniedHandler(restAuthEntryPoint))
                .addFilterBefore(new JwtAuthenticationFilter(aud, jwtTokenProvider, redisTemplate,
                        loaderOf(aud)), UsernamePasswordAuthenticationFilter.class)
                .build();
    }

    /** 按端选取已注册的 AccountLoader 实现；骨架阶段可能不存在 */
    private AccountLoader loaderOf(String aud) {
        return accountLoaders.orderedStream()
                .filter(loader -> aud.equals(loader.aud()))
                .findFirst()
                .orElseGet(() -> new AccountLoader() {
                    @Override
                    public String aud() {
                        return aud;
                    }

                    @Override
                    public Optional<com.yunshu.zhixue.security.LoginUser> load(Long accountId) {
                        return Optional.empty();
                    }
                });
    }

    /** 密码哈希（BCrypt，03 §4.1 password_hash） */
    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    /**
     * 同域部署（D20）下本不需要 CORS；此配置仅为本地两端 dev server
     * （不同端口）联调放行，生产由 Nginx 统一入口，不产生跨域请求。
     */
    @Bean
    public CorsConfigurationSource corsConfigurationSource() {
        CorsConfiguration configuration = new CorsConfiguration();
        configuration.setAllowedOriginPatterns(List.of(
                "http://localhost:*", "http://127.0.0.1:*"));
        configuration.setAllowedMethods(List.of("GET", "POST", "PUT", "DELETE", "OPTIONS"));
        configuration.setAllowedHeaders(List.of("*"));
        configuration.setExposedHeaders(List.of("Content-Disposition"));
        configuration.setAllowCredentials(true);
        configuration.setMaxAge(3600L);
        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", configuration);
        return source;
    }
}