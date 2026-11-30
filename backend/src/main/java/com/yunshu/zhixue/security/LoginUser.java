package com.yunshu.zhixue.security;

import lombok.Builder;
import lombok.Getter;

import java.util.Set;

/**
 * 当前登录主体（写入 SecurityContext）。
 *
 * <p>权限码<strong>不在令牌中携带</strong>，由过滤器按请求从数据库装载（04 §2.8 X9），
 * 使「账号禁用 / 角色权限调整」立即生效。
 */
@Getter
@Builder
public class LoginUser {

    /** 账号主键：学员端为 student.id，管理端为 admin_user.id */
    private final Long id;
    /** 登录账号（学员手机号 / 管理员用户名） */
    private final String account;
    /** 端标识：portal / admin（对应 SecurityConstants.AUD_*） */
    private final String aud;
    /** 角色编码（管理端；学员端为空） */
    private final String roleCode;
    /** 叶子权限码集合（管理端；学员端为空集合） */
    @Builder.Default
    private final Set<String> permissions = Set.of();

    public boolean isSuperAdmin() {
        return SecurityConstants.ROLE_SUPER_ADMIN.equals(roleCode);
    }

    public boolean hasPermission(String code) {
        return isSuperAdmin() || permissions.contains(code);
    }
}