package com.yunshu.zhixue.modules.auth.dto;

import java.util.List;

/**
 * 当前管理员信息（04 A-A04）：供前端菜单过滤与按钮级权限渲染。
 *
 * @param permissions 叶子权限码；超管返回全部 33 项
 */
public record AdminProfileResponse(
        Long id,
        String account,
        Long roleId,
        String roleName,
        String roleCode,
        List<String> permissions
) {
}
