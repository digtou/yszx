package com.yunshu.zhixue.modules.auth.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.yunshu.zhixue.common.constant.AppConstants;
import com.yunshu.zhixue.common.constant.RedisKeys;
import com.yunshu.zhixue.common.exception.BizException;
import com.yunshu.zhixue.common.exception.ErrorCode;
import com.yunshu.zhixue.common.util.TimeUtil;
import com.yunshu.zhixue.modules.auth.dto.SmsCodeRequest;
import com.yunshu.zhixue.modules.auth.dto.SmsCodeResponse;
import com.yunshu.zhixue.modules.auth.dto.SmsType;
import com.yunshu.zhixue.modules.student.entity.Student;
import com.yunshu.zhixue.modules.student.mapper.StudentMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.security.SecureRandom;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;

/**
 * 短信验证码服务（04 P-A01 / §2.12 频控）。
 *
 * <p>真流程 + 开发态模拟通道（D4-23 同期确认）：验证码一律落 Redis（6 位、TTL 5min）、
 * 60s 冷却、每日 ≤10 次、连续 5 次校验失败作废；无真实短信通道，验证码打进后端日志，
 * 且仅 dev profile 在响应中回显 {@code devCode}（生产恒为 null）。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class SmsCodeService {

    private static final ZoneId SHANGHAI = ZoneId.of(AppConstants.ZONE_ASIA_SHANGHAI);
    private static final SecureRandom RANDOM = new SecureRandom();

    private final StringRedisTemplate redisTemplate;
    private final StudentMapper studentMapper;

    @Value("${spring.profiles.active:}")
    private String activeProfile;

    /** 发送验证码（P-A01）：冷却/日限/注册态校验后签发 */
    public SmsCodeResponse send(SmsCodeRequest request) {
        String mobile = request.mobile();
        SmsType type = request.type();

        // 注册态校验（P-A01 规则③）：register 已注册 → 20001；reset 未注册 → 10003；
        // login 不校验（未注册手机号也发码，提交登录时才提示，避免探测手机号）
        boolean registered = countByMobile(mobile) > 0;
        if (type == SmsType.register && registered) {
            throw BizException.of(ErrorCode.CONTACT_OCCUPIED, "该手机号已注册，请直接登录");
        }
        if (type == SmsType.reset && !registered) {
            throw BizException.of(ErrorCode.NOT_FOUND, "该手机号尚未注册");
        }

        // 60s 冷却
        String cooldownKey = RedisKeys.SMS_COOLDOWN + mobile;
        if (Boolean.TRUE.equals(redisTemplate.hasKey(cooldownKey))) {
            throw BizException.of(ErrorCode.RATE_LIMITED, "发送过于频繁，请 60 秒后再试");
        }

        // 每日 ≤10 次（上海自然日，D17 同口径）
        String dayKey = RedisKeys.SMS_DAY_COUNT + mobile;
        Long sent = redisTemplate.opsForValue().increment(dayKey);
        if (sent != null && sent == 1L) {
            LocalDateTime dayEnd = TimeUtil.dayEndUtcExclusive(LocalDate.now(SHANGHAI));
            long ttl = Math.max(1, Duration.between(LocalDateTime.now(ZoneOffset.UTC), dayEnd).getSeconds());
            redisTemplate.expire(dayKey, Duration.ofSeconds(ttl));
        }
        if (sent != null && sent > AppConstants.SMS_DAILY_LIMIT) {
            throw BizException.of(ErrorCode.SMS_DAILY_LIMIT);
        }

        String code = String.format("%06d", RANDOM.nextInt(1_000_000));
        redisTemplate.opsForValue().set(
                codeKey(type, mobile), code, Duration.ofMinutes(AppConstants.SMS_CODE_TTL_MINUTES));
        redisTemplate.opsForValue().set(cooldownKey, "1", Duration.ofSeconds(AppConstants.SMS_COOLDOWN_SECONDS));
        // 验证码打进后端日志（无短信通道时联调依据）
        log.info("短信验证码已签发 type={} mobile={} code={} ttlMinutes={}",
                type, mobile, code, AppConstants.SMS_CODE_TTL_MINUTES);

        String devCode = activeProfile != null && activeProfile.contains("dev") ? code : null;
        return new SmsCodeResponse((int) (AppConstants.SMS_CODE_TTL_MINUTES * 60), devCode);
    }

    /**
     * 校验验证码（P-A02/P-A04 共用）：校验通过删除验证码与失败计数；
     * 连续 5 次失败该验证码作废（§2.12）。
     */
    public void verify(SmsType type, String mobile, String code) {
        String key = codeKey(type, mobile);
        String expected = redisTemplate.opsForValue().get(key);
        if (expected == null || !expected.equals(code)) {
            recordVerifyFail(type, mobile);
            throw BizException.of(ErrorCode.SMS_CODE_INVALID);
        }
        redisTemplate.delete(key);
        redisTemplate.delete(verifyFailKey(type, mobile));
    }

    private void recordVerifyFail(SmsType type, String mobile) {
        String failKey = verifyFailKey(type, mobile);
        Long fails = redisTemplate.opsForValue().increment(failKey);
        if (fails != null && fails == 1L) {
            redisTemplate.expire(failKey, Duration.ofMinutes(AppConstants.SMS_CODE_TTL_MINUTES));
        }
        if (fails != null && fails >= AppConstants.SMS_VERIFY_FAIL_THRESHOLD) {
            redisTemplate.delete(codeKey(type, mobile));
            log.info("验证码连续校验失败达阈值已作废 type={} mobile={}", type, mobile);
        }
    }

    private long countByMobile(String mobile) {
        return studentMapper.selectCount(Wrappers.<Student>lambdaQuery()
                .eq(Student::getMobile, mobile));
    }

    private static String codeKey(SmsType type, String mobile) {
        return RedisKeys.SMS_CODE + type.name() + ":" + mobile;
    }

    private static String verifyFailKey(SmsType type, String mobile) {
        return RedisKeys.SMS_FAIL + type.name() + ":" + mobile;
    }
}
