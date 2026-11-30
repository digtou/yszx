package com.yunshu.zhixue.modules.system.controller;

import com.yunshu.zhixue.common.response.ApiResponse;
import com.yunshu.zhixue.modules.system.dto.SettingResponse;
import com.yunshu.zhixue.modules.system.dto.SettingSaveRequest;
import com.yunshu.zhixue.modules.system.service.SystemSettingService;
import com.yunshu.zhixue.security.RequirePermission;
import com.yunshu.zhixue.support.log.OperationLog;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 系统设置接口（04 §5.12 A-T01~A-T03）：GET 登录即可，保存/恢复需 system:setting。
 */
@RestController
@RequestMapping("/api/admin/v1/settings")
@RequiredArgsConstructor
public class AdminSettingController {

    private final SystemSettingService settingService;

    /** A-T01 读取设置（登录即可，后台框架渲染需要） */
    @GetMapping
    public ApiResponse<SettingResponse> get() {
        return ApiResponse.ok(settingService.get());
    }

    /** A-T02 保存设置（返回保存后最新配置） */
    @PutMapping
    @RequirePermission("system:setting")
    @OperationLog(value = "修改", targetType = "系统设置", targetName = "系统设置")
    public ApiResponse<SettingResponse> save(@Valid @RequestBody SettingSaveRequest request) {
        return ApiResponse.ok(settingService.save(request));
    }

    /** A-T03 恢复默认设置（前端二次确认） */
    @PostMapping("/reset")
    @RequirePermission("system:setting")
    @OperationLog(value = "修改", targetType = "系统设置", targetName = "恢复默认设置")
    public ApiResponse<SettingResponse> reset() {
        return ApiResponse.ok(settingService.reset());
    }
}
