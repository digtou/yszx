package com.yunshu.zhixue.modules.system.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * 系统设置保存入参（04 A-T02）：空白字符串统一按「清空该项」存 NULL。
 */
public record SettingSaveRequest(

        @NotBlank(message = "平台名称不能为空")
        @Size(max = 50, message = "平台名称长度不能超过 50")
        String siteName,

        @Size(max = 255, message = "平台描述长度不能超过 255")
        String siteDescription,

        @Size(max = 255, message = "Logo URL 长度不能超过 255")
        String logoUrl,

        @Size(max = 255, message = "默认头像 URL 长度不能超过 255")
        String defaultAvatar
) {
}
