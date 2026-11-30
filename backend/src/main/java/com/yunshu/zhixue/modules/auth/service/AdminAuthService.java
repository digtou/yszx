package com.yunshu.zhixue.modules.auth.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.yunshu.zhixue.common.constant.AppConstants;
import com.yunshu.zhixue.common.constant.RedisKeys;
import com.yunshu.zhixue.common.exception.BizException;
import com.yunshu.zhixue.common.exception.ErrorCode;
import com.yunshu.zhixue.modules.auth.dto.AdminLoginRequest;
import com.yunshu.zhixue.modules.auth.dto.AdminProfileResponse;
import com.yunshu.zhixue.modules.system.entity.AdminUser;
import com.yunshu.zhixue.modules.system.entity.Permission;
import com.yunshu.zhixue.modules.system.entity.Role;
import com.yunshu.zhixue.modules.system.mapper.AdminUserMapper;
import com.yunshu.zhixue.modules.system.mapper.PermissionMapper;
import com.yunshu.zhixue.modules.system.mapper.RoleMapper;
import com.yunshu.zhixue.modules.system.mapper.RolePermissionMapper;
import com.yunshu.zhixue.security.JwtProperties;
import com.yunshu.zhixue.security.JwtTokenProvider;
import com.yunshu.zhixue.security.LoginUser;
import com.yunshu.zhixue.security.SecurityConstants;
import com.yunshu.zhixue.support.log.IpContext;
import com.yunshu.zhixue.support.log.OperationLogEvent;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;
import java.util.TreeSet;
import java.util.stream.Collectors;

/**
 * 后台认证服务（04 A-A01~A-A04）。
 *
 * <p>登录：用户名→手机号顺序命中，失败计数锁定（连续 5 次锁 5 分钟，04 §2.12）；
 * 登出/令牌替换将 jti 写入黑名单（04 §2.2）；登录/登出显式发布操作日志事件（04 §5.11）。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AdminAuthService {

    private final AdminUserMapper adminUserMapper;
    private final RoleMapper roleMapper;
    private final PermissionMapper permissionMapper;
    private final RolePermissionMapper rolePermissionMapper;
    private final JwtTokenProvider jwtTokenProvider;
    private final JwtProperties jwtProperties;
    private final StringRedisTemplate redisTemplate;
    private final PasswordEncoder passwordEncoder;
    private final ApplicationEventPublisher eventPublisher;

    /** 后台登录（A-A01） */
    public JwtTokenProvider.TokenPair login(AdminLoginRequest request) {
        String failKey = RedisKeys.LOGIN_FAIL + SecurityConstants.AUD_ADMIN + ":" + request.account();
        if (isLocked(failKey)) {
            throw BizException.of(ErrorCode.ADMIN_LOCKED);
        }

        AdminUser user = findUser(request.account());
        if (user == null || !passwordEncoder.matches(request.password(), user.getPasswordHash())) {
            recordFail(failKey);
            throw BizException.of(ErrorCode.ADMIN_CREDENTIAL_INVALID);
        }
        if (user.getStatus() == null || user.getStatus() != 1) {
            throw BizException.of(ErrorCode.ADMIN_DISABLED);
        }

        redisTemplate.delete(failKey);
        // 存储统一 UTC（04 §2.11）：JVM 为 +08，必须显式取 UTC 时间
        user.setLastLoginAt(LocalDateTime.now(java.time.ZoneOffset.UTC));
        adminUserMapper.updateById(user);

        JwtTokenProvider.TokenPair pair =
                jwtTokenProvider.issue(SecurityConstants.AUD_ADMIN, user.getId(), user.getUsername());
        publishLogEvent(user, "登录");
        return pair;
    }

    /** 刷新令牌（A-A02）：旧刷新令牌立即失效，旧访问令牌一并拉黑 */
    public JwtTokenProvider.TokenPair refresh(String refreshToken, String oldAccessToken) {
        JwtTokenProvider.TokenPayload payload = parseQuietly(refreshToken, true);
        if (payload == null || isBlacklisted(payload.jti())) {
            throw BizException.of(ErrorCode.UNAUTHORIZED);
        }
        AdminUser user = adminUserMapper.selectById(payload.userId());
        if (user == null || user.getStatus() == null || user.getStatus() != 1) {
            throw BizException.of(ErrorCode.UNAUTHORIZED);
        }
        blacklist(payload.jti(), jwtProperties.getAdmin().getRefreshTtlSeconds());
        JwtTokenProvider.TokenPayload oldAccess = parseQuietly(oldAccessToken, false);
        if (oldAccess != null) {
            blacklist(oldAccess.jti(), jwtProperties.getAdmin().getAccessTtlSeconds());
        }
        return jwtTokenProvider.issue(SecurityConstants.AUD_ADMIN, user.getId(), user.getUsername());
    }

    /** 登出（A-A03）：新旧令牌全部拉黑 */
    public void logout(String accessToken, String refreshToken, LoginUser user) {
        JwtTokenProvider.TokenPayload access = parseQuietly(accessToken, false);
        if (access != null) {
            blacklist(access.jti(), jwtProperties.getAdmin().getAccessTtlSeconds());
        }
        JwtTokenProvider.TokenPayload refresh = parseQuietly(refreshToken, true);
        if (refresh != null) {
            blacklist(refresh.jti(), jwtProperties.getAdmin().getRefreshTtlSeconds());
        }
        publishLogEvent(user.getId(), user.getAccount(), "登出");
    }

    /** 当前管理员信息（A-A04） */
    public AdminProfileResponse profile(LoginUser loginUser) {
        AdminUser user = adminUserMapper.selectById(loginUser.getId());
        if (user == null) {
            throw BizException.of(ErrorCode.UNAUTHORIZED);
        }
        Role role = roleMapper.selectById(user.getRoleId());
        if (role == null) {
            throw BizException.of(ErrorCode.UNAUTHORIZED);
        }
        List<String> permissions = SecurityConstants.ROLE_SUPER_ADMIN.equals(role.getCode())
                ? allLeafCodes()
                : leafCodesOfRole(role.getId());
        return new AdminProfileResponse(user.getId(), user.getUsername(),
                role.getId(), role.getName(), role.getCode(), permissions);
    }

    // ---------- 私有辅助 ----------

    /** 先按用户名、未命中再按手机号（A-A01 Q4 定稿） */
    private AdminUser findUser(String account) {
        AdminUser byName = adminUserMapper.selectOne(Wrappers.<AdminUser>lambdaQuery()
                .eq(AdminUser::getUsername, account).last("LIMIT 1"));
        if (byName != null) {
            return byName;
        }
        return adminUserMapper.selectOne(Wrappers.<AdminUser>lambdaQuery()
                .eq(AdminUser::getMobile, account).last("LIMIT 1"));
    }

    private boolean isLocked(String failKey) {
        String count = redisTemplate.opsForValue().get(failKey);
        return count != null && Long.parseLong(count) >= AppConstants.LOGIN_FAIL_THRESHOLD;
    }

    /** 失败计数 +5 分钟窗口；达到阈值后该窗口即锁定期 */
    private void recordFail(String failKey) {
        Long count = redisTemplate.opsForValue().increment(failKey);
        redisTemplate.expire(failKey, Duration.ofMinutes(AppConstants.LOGIN_LOCK_MINUTES));
        if (count != null && count >= AppConstants.LOGIN_FAIL_THRESHOLD) {
            log.info("登录失败锁定 aud={} count={}", SecurityConstants.AUD_ADMIN, count);
        }
    }

    private JwtTokenProvider.TokenPayload parseQuietly(String token, boolean expectRefresh) {
        if (token == null || token.isBlank()) {
            return null;
        }
        try {
            return jwtTokenProvider.parse(token, SecurityConstants.AUD_ADMIN, expectRefresh);
        } catch (Exception e) {
            return null;
        }
    }

    /** jti 拉黑；TTL 取令牌寿命上限，保证黑名单覆盖令牌剩余有效期（04 §2.2） */
    private void blacklist(String jti, long ttlSeconds) {
        if (jti != null) {
            redisTemplate.opsForValue().set(RedisKeys.TOKEN_BLACKLIST + jti, "1", Duration.ofSeconds(ttlSeconds));
        }
    }

    private boolean isBlacklisted(String jti) {
        return jti != null && Boolean.TRUE.equals(redisTemplate.hasKey(RedisKeys.TOKEN_BLACKLIST + jti));
    }

    private List<String> allLeafCodes() {
        return permissionMapper.selectList(Wrappers.<Permission>lambdaQuery()
                        .eq(Permission::getType, 2)).stream()
                .map(Permission::getCode).toList();
    }

    private List<String> leafCodesOfRole(Long roleId) {
        List<Long> ids = rolePermissionMapper.selectList(Wrappers.lambdaQuery(
                        com.yunshu.zhixue.modules.system.entity.RolePermission.class)
                        .eq(com.yunshu.zhixue.modules.system.entity.RolePermission::getRoleId, roleId))
                .stream().map(com.yunshu.zhixue.modules.system.entity.RolePermission::getPermissionId).toList();
        if (ids.isEmpty()) {
            return List.of();
        }
        return permissionMapper.selectBatchIds(ids).stream()
                .filter(p -> p.getType() != null && p.getType() == 2)
                .map(Permission::getCode)
                .collect(Collectors.collectingAndThen(Collectors.toCollection(TreeSet::new),
                        sorted -> List.copyOf(sorted)));
    }

    private void publishLogEvent(AdminUser user, String action) {
        publishLogEvent(user.getId(), user.getUsername(), action);
    }

    private void publishLogEvent(Long userId, String account, String action) {
        eventPublisher.publishEvent(new OperationLogEvent(
                userId, account, action, "登录会话", account, IpContext.get()));
    }
}
