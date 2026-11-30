package com.yunshu.zhixue.modules.system.dto;

/**
 * 角色下拉选项（04 A-M09）：排除超管角色，供用户管理筛选与表单使用。
 */
public record RoleOptionResponse(Long id, String name, String code) {
}
