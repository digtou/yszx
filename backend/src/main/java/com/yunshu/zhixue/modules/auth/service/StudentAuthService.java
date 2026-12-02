package com.yunshu.zhixue.modules.auth.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.yunshu.zhixue.common.constant.AppConstants;
import com.yunshu.zhixue.common.constant.RedisKeys;
import com.yunshu.zhixue.common.exception.BizException;
import com.yunshu.zhixue.common.exception.ErrorCode;
import com.yunshu.zhixue.modules.auth.dto.SmsType;
import com.yunshu.zhixue.modules.auth.dto.StudentPasswordLoginRequest;
import com.yunshu.zhixue.modules.auth.dto.StudentRegisterRequest;
import com.yunshu.zhixue.modules.auth.dto.StudentSmsLoginRequest;
import com.yunshu.zhixue.modules.student.entity.Student;
import com.yunshu.zhixue.modules.student.mapper.StudentMapper;
import com.yunshu.zhixue.security.JwtProperties;
import com.yunshu.zhixue.security.JwtTokenProvider;
import com.yunshu.zhixue.security.SecurityConstants;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;

/**
 * 学员端认证服务（04 P-A02~P-A04、P-A07、P-A08）。
 *
 * <p>模式同 {@link AdminAuthService}（账号表经 Mapper 直读，04 X9 认证口径）：
 * 密码登录失败计数 5 次锁 5 分钟（§2.12）；验证码登录先验码再查账号（防手机号探测）；
 * 刷新轮换时旧双令牌全部拉黑；登出按 jti 拉黑、幂等。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class StudentAuthService {

    private final StudentMapper studentMapper;
    private final SmsCodeService smsCodeService;
    private final JwtTokenProvider jwtTokenProvider;
    private final JwtProperties jwtProperties;
    private final StringRedisTemplate redisTemplate;
    private final PasswordEncoder passwordEncoder;

    /** 注册（P-A02）：验码 → 手机号唯一 → 落库（默认昵称「用户+后4位」）→ 签发双令牌 */
    @Transactional
    public JwtTokenProvider.TokenPair register(StudentRegisterRequest request) {
        smsCodeService.verify(SmsType.register, request.mobile(), request.code());

        Long exists = studentMapper.selectCount(Wrappers.<Student>lambdaQuery()
                .eq(Student::getMobile, request.mobile()));
        if (exists != null && exists > 0) {
            throw BizException.of(ErrorCode.CONTACT_OCCUPIED, "该手机号已注册");
        }

        Student student = new Student();
        student.setMobile(request.mobile());
        student.setPasswordHash(passwordEncoder.encode(request.password()));
        student.setNickname("用户" + request.mobile().substring(request.mobile().length() - 4));
        student.setStatus(1);
        student.setGender(0);
        try {
            studentMapper.insert(student);
        } catch (DataIntegrityViolationException e) {
            // uk_student_mobile 含逻辑删除行（删除后占位），并发/已删占用同样收敛为 20001
            throw BizException.of(ErrorCode.CONTACT_OCCUPIED, "该手机号已注册");
        }
        return issue(student);
    }

    /** 密码登录（P-A03）：手机号或邮箱命中；失败 5 次锁 5 分钟；禁用 → 20005 */
    public JwtTokenProvider.TokenPair passwordLogin(StudentPasswordLoginRequest request) {
        String account = request.account().trim();
        String failKey = RedisKeys.LOGIN_FAIL + SecurityConstants.AUD_PORTAL + ":" + account;
        if (isLocked(failKey)) {
            throw BizException.of(ErrorCode.ACCOUNT_LOCKED);
        }

        Student student = findAccount(account);
        if (student == null || !passwordEncoder.matches(request.password(), student.getPasswordHash())) {
            recordFail(failKey);
            throw BizException.of(ErrorCode.ACCOUNT_OR_PASSWORD_INVALID);
        }
        if (student.getStatus() == null || student.getStatus() != 1) {
            throw BizException.of(ErrorCode.STUDENT_DISABLED);
        }

        redisTemplate.delete(failKey);
        touchLastLogin(student);
        return issue(student);
    }

    /** 验证码登录（P-A04）：先验码（同频控与作废口径）再查账号 */
    public JwtTokenProvider.TokenPair smsLogin(StudentSmsLoginRequest request) {
        smsCodeService.verify(SmsType.login, request.mobile(), request.code());

        Student student = studentMapper.selectOne(Wrappers.<Student>lambdaQuery()
                .eq(Student::getMobile, request.mobile()).last("LIMIT 1"));
        if (student == null) {
            throw BizException.of(ErrorCode.NOT_FOUND, "该手机号尚未注册，请先注册");
        }
        if (student.getStatus() == null || student.getStatus() != 1) {
            throw BizException.of(ErrorCode.STUDENT_DISABLED);
        }
        touchLastLogin(student);
        return issue(student);
    }

    /** 刷新令牌（P-A07）：旧刷新/访问令牌立即拉黑，轮换签发新双令牌 */
    public JwtTokenProvider.TokenPair refresh(String refreshToken, String oldAccessToken) {
        JwtTokenProvider.TokenPayload payload = parseQuietly(refreshToken, true);
        if (payload == null || isBlacklisted(payload.jti())) {
            throw BizException.of(ErrorCode.UNAUTHORIZED);
        }
        Student student = studentMapper.selectById(payload.userId());
        if (student == null || student.getStatus() == null || student.getStatus() != 1) {
            throw BizException.of(ErrorCode.UNAUTHORIZED);
        }
        blacklist(payload.jti(), jwtProperties.getPortal().getRefreshTtlSeconds());
        JwtTokenProvider.TokenPayload oldAccess = parseQuietly(oldAccessToken, false);
        if (oldAccess != null) {
            blacklist(oldAccess.jti(), jwtProperties.getPortal().getAccessTtlSeconds());
        }
        return issue(student);
    }

    /**
     * 登出（P-A08）：按令牌 jti 拉黑（不依赖登录上下文，幂等）。
     * 路径在公开放行段内，只要令牌本身合法即拉黑；无效/过期令牌直接忽略。
     */
    public void logout(String accessToken, String refreshToken) {
        JwtTokenProvider.TokenPayload access = parseQuietly(accessToken, false);
        if (access != null) {
            blacklist(access.jti(), jwtProperties.getPortal().getAccessTtlSeconds());
        }
        JwtTokenProvider.TokenPayload refresh = parseQuietly(refreshToken, true);
        if (refresh != null) {
            blacklist(refresh.jti(), jwtProperties.getPortal().getRefreshTtlSeconds());
        }
    }

    // ---------- 私有辅助 ----------

    /** 手机号精确命中；否则按邮箱唯一命中（uk_student_email 保证唯一，仍按「恰好一条」防御） */
    private Student findAccount(String account) {
        if (account.matches(AppConstants.MOBILE_REGEX)) {
            return studentMapper.selectOne(Wrappers.<Student>lambdaQuery()
                    .eq(Student::getMobile, account).last("LIMIT 1"));
        }
        List<Student> byEmail = studentMapper.selectList(Wrappers.<Student>lambdaQuery()
                .eq(Student::getEmail, account));
        return byEmail.size() == 1 ? byEmail.get(0) : null;
    }

    private JwtTokenProvider.TokenPair issue(Student student) {
        return jwtTokenProvider.issue(SecurityConstants.AUD_PORTAL, student.getId(), student.getMobile());
    }

    private void touchLastLogin(Student student) {
        // 存储统一 UTC（04 §2.11）
        student.setLastLoginAt(LocalDateTime.now(java.time.ZoneOffset.UTC));
        studentMapper.updateById(student);
    }

    private boolean isLocked(String failKey) {
        String count = redisTemplate.opsForValue().get(failKey);
        return count != null && Long.parseLong(count) >= AppConstants.LOGIN_FAIL_THRESHOLD;
    }

    private void recordFail(String failKey) {
        Long count = redisTemplate.opsForValue().increment(failKey);
        redisTemplate.expire(failKey, Duration.ofMinutes(AppConstants.LOGIN_LOCK_MINUTES));
        if (count != null && count >= AppConstants.LOGIN_FAIL_THRESHOLD) {
            log.info("学员登录失败锁定 aud={} count={}", SecurityConstants.AUD_PORTAL, count);
        }
    }

    private JwtTokenProvider.TokenPayload parseQuietly(String token, boolean expectRefresh) {
        if (token == null || token.isBlank()) {
            return null;
        }
        try {
            return jwtTokenProvider.parse(token, SecurityConstants.AUD_PORTAL, expectRefresh);
        } catch (Exception e) {
            return null;
        }
    }

    private void blacklist(String jti, long ttlSeconds) {
        if (jti != null) {
            redisTemplate.opsForValue().set(RedisKeys.TOKEN_BLACKLIST + jti, "1",
                    Duration.ofSeconds(ttlSeconds));
        }
    }

    private boolean isBlacklisted(String jti) {
        return jti != null && Boolean.TRUE.equals(redisTemplate.hasKey(RedisKeys.TOKEN_BLACKLIST + jti));
    }
}
