package com.yunshu.zhixue.modules.auth.controller;

import com.yunshu.zhixue.common.response.ApiResponse;
import com.yunshu.zhixue.modules.auth.dto.AdminLoginRequest;
import com.yunshu.zhixue.modules.auth.dto.AdminProfileResponse;
import com.yunshu.zhixue.modules.auth.service.AdminAuthService;
import com.yunshu.zhixue.security.CurrentUser;
import com.yunshu.zhixue.security.JwtTokenProvider;
import com.yunshu.zhixue.security.SecurityConstants;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 后台认证接口（04 §5.1 A-A01~A-A04）：登录/刷新/登出/当前管理员信息。
 */
@RestController
@RequestMapping("/api/admin/v1/auth")
@RequiredArgsConstructor
public class AdminAuthController {

    private final AdminAuthService adminAuthService;

    /** A-A01 后台登录（公开） */
    @PostMapping("/login")
    public ApiResponse<JwtTokenProvider.TokenPair> login(@Valid @RequestBody AdminLoginRequest request) {
        return ApiResponse.ok(adminAuthService.login(request));
    }

    /** A-A02 刷新令牌（公开，携带 X-Refresh-Token） */
    @PostMapping("/refresh")
    public ApiResponse<JwtTokenProvider.TokenPair> refresh(
            @RequestHeader(SecurityConstants.HEADER_REFRESH_TOKEN) String refreshToken,
            @RequestHeader(value = SecurityConstants.HEADER_AUTHORIZATION, required = false)
            String authorization) {
        return ApiResponse.ok(adminAuthService.refresh(refreshToken, extractBearer(authorization)));
    }

    /** A-A03 登出 */
    @PostMapping("/logout")
    public ApiResponse<Void> logout(
            @RequestHeader(value = SecurityConstants.HEADER_REFRESH_TOKEN, required = false)
            String refreshToken,
            @RequestHeader(value = SecurityConstants.HEADER_AUTHORIZATION, required = false)
            String authorization) {
        adminAuthService.logout(extractBearer(authorization), refreshToken, CurrentUser.require());
        return ApiResponse.ok();
    }

    /** A-A04 当前管理员信息（登录即可） */
    @GetMapping("/profile")
    public ApiResponse<AdminProfileResponse> profile() {
        return ApiResponse.ok(adminAuthService.profile(CurrentUser.require()));
    }

    private String extractBearer(String authorization) {
        if (authorization != null && authorization.startsWith(SecurityConstants.BEARER_PREFIX)) {
            return authorization.substring(SecurityConstants.BEARER_PREFIX.length());
        }
        return null;
    }
}
