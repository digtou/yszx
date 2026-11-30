package com.yunshu.zhixue.modules.system.dto;

import java.util.List;

/**
 * 角色卡片（04 A-L01）：全量返回不分页；超管角色展示「全部权限」标签。
 *
 * @param permissions 叶子权限码数组（超管返回其全部授权数据）
 */
public record RoleCardResponse(
        Long id,
        String name,
        String code,
        String description,
        long userCount,
        boolean isSuperAdmin,
        List<String> permissions
) {
}
