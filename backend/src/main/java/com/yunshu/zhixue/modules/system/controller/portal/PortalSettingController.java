package com.yunshu.zhixue.modules.system.controller.portal;

import com.yunshu.zhixue.common.response.ApiResponse;
import com.yunshu.zhixue.modules.system.dto.SettingResponse;
import com.yunshu.zhixue.modules.system.service.SystemSettingService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 学员端站点配置（04 §4.9 P-S01，公开接口，D4-23）。
 *
 * <p>导航栏/页脚/浏览器标题的平台名称与 Logo 由后台「系统设置」驱动，
 * 与管理端 A-T01 共用同一份配置与响应结构。
 */
@RestController
@RequestMapping("/api/portal/v1")
@RequiredArgsConstructor
public class PortalSettingController {

    private final SystemSettingService systemSettingService;

    /** P-S01 站点配置（公开，无需登录） */
    @GetMapping("/settings")
    public ApiResponse<SettingResponse> settings() {
        return ApiResponse.ok(systemSettingService.get());
    }
}
