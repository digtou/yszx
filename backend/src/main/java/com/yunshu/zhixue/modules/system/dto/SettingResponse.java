package com.yunshu.zhixue.modules.system.dto;

/**
 * 系统设置响应（04 A-T01）：siteName 空时兜底常量，其余空值按 null 返回。
 */
public record SettingResponse(
        String siteName,
        String siteDescription,
        String logoUrl,
        String defaultAvatar
) {
}
