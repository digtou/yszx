package com.yunshu.zhixue.modules.student.controller.portal;

import com.yunshu.zhixue.common.response.ApiResponse;
import com.yunshu.zhixue.modules.student.dto.ProfileUpdateRequest;
import com.yunshu.zhixue.modules.student.dto.PortalProfileResponse;
import com.yunshu.zhixue.modules.student.service.StudentService;
import com.yunshu.zhixue.security.CurrentUser;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 学员端个人中心（04 §4.8 P-M01/P-M02，登录即可）。
 * P-M03（修改密码）、P-M04（新手引导）本轮未实现，编号保留。
 */
@RestController
@RequestMapping("/api/portal/v1/profile")
@RequiredArgsConstructor
public class PortalProfileController {

    private final StudentService studentService;

    /** P-M01 个人信息：脱敏手机号 + 学习统计 */
    @GetMapping
    public ApiResponse<PortalProfileResponse> profile() {
        return ApiResponse.ok(studentService.portalProfile(CurrentUser.requireId()));
    }

    /** P-M02 修改资料（全量提交，返回修改后的最新信息） */
    @PutMapping
    public ApiResponse<PortalProfileResponse> update(
            @Valid @RequestBody ProfileUpdateRequest request) {
        return ApiResponse.ok(
                studentService.updatePortalProfile(CurrentUser.requireId(), request));
    }
}
