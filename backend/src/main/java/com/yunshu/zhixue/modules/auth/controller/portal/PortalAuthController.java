package com.yunshu.zhixue.modules.auth.controller.portal;

import com.yunshu.zhixue.common.response.ApiResponse;
import com.yunshu.zhixue.modules.auth.dto.SmsCodeRequest;
import com.yunshu.zhixue.modules.auth.dto.SmsCodeResponse;
import com.yunshu.zhixue.modules.auth.dto.StudentPasswordLoginRequest;
import com.yunshu.zhixue.modules.auth.dto.StudentRegisterRequest;
import com.yunshu.zhixue.modules.auth.dto.StudentSmsLoginRequest;
import com.yunshu.zhixue.modules.auth.service.SmsCodeService;
import com.yunshu.zhixue.modules.auth.service.StudentAuthService;
import com.yunshu.zhixue.security.JwtTokenProvider;
import com.yunshu.zhixue.security.SecurityConstants;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 学员认证接口（04 §4.1 P-A01~P-A04、P-A07、P-A08）。
 *
 * <p>P-A01~A04、A07 在 {@code PORTAL_PERMIT_ALL} 放行（auth/**）；
 * 登出按令牌拉黑、不依赖登录上下文（幂等）。
 * P-A05/P-A06（找回密码）本轮未实现，编号保留。
 */
@RestController
@RequestMapping("/api/portal/v1/auth")
@RequiredArgsConstructor
public class PortalAuthController {

    private final SmsCodeService smsCodeService;
    private final StudentAuthService studentAuthService;

    /** P-A01 发送短信验证码（公开；dev profile 响应含 devCode 明文） */
    @PostMapping("/sms-code")
    public ApiResponse<SmsCodeResponse> sendSmsCode(@Valid @RequestBody SmsCodeRequest request) {
        return ApiResponse.ok(smsCodeService.send(request));
    }

    /** P-A02 注册（公开）：成功即签发双令牌（前端自动登录跳首页） */
    @PostMapping("/register")
    public ApiResponse<JwtTokenProvider.TokenPair> register(
            @Valid @RequestBody StudentRegisterRequest request) {
        return ApiResponse.ok(studentAuthService.register(request));
    }

    /** P-A03 密码登录（公开）：手机号或邮箱 */
    @PostMapping("/login/password")
    public ApiResponse<JwtTokenProvider.TokenPair> loginByPassword(
            @Valid @RequestBody StudentPasswordLoginRequest request) {
        return ApiResponse.ok(studentAuthService.passwordLogin(request));
    }

    /** P-A04 验证码登录（公开）：先验码再查账号 */
    @PostMapping("/login/sms")
    public ApiResponse<JwtTokenProvider.TokenPair> loginBySms(
            @Valid @RequestBody StudentSmsLoginRequest request) {
        return ApiResponse.ok(studentAuthService.smsLogin(request));
    }

    /** P-A07 刷新令牌（公开，携带 X-Refresh-Token；旧双令牌立即失效） */
    @PostMapping("/refresh")
    public ApiResponse<JwtTokenProvider.TokenPair> refresh(
            @RequestHeader(SecurityConstants.HEADER_REFRESH_TOKEN) String refreshToken,
            @RequestHeader(value = SecurityConstants.HEADER_AUTHORIZATION, required = false)
            String authorization) {
        return ApiResponse.ok(studentAuthService.refresh(refreshToken, extractBearer(authorization)));
    }

    /** P-A08 登出（按 jti 拉黑，幂等；重复登出返回成功） */
    @PostMapping("/logout")
    public ApiResponse<Void> logout(
            @RequestHeader(value = SecurityConstants.HEADER_REFRESH_TOKEN, required = false)
            String refreshToken,
            @RequestHeader(value = SecurityConstants.HEADER_AUTHORIZATION, required = false)
            String authorization) {
        studentAuthService.logout(extractBearer(authorization), refreshToken);
        return ApiResponse.ok();
    }

    private String extractBearer(String authorization) {
        if (authorization != null && authorization.startsWith(SecurityConstants.BEARER_PREFIX)) {
            return authorization.substring(SecurityConstants.BEARER_PREFIX.length());
        }
        return null;
    }
}
