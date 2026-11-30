package com.yunshu.zhixue.modules.auth.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.yunshu.zhixue.modules.system.entity.AdminUser;
import com.yunshu.zhixue.modules.system.entity.Permission;
import com.yunshu.zhixue.modules.system.entity.Role;
import com.yunshu.zhixue.modules.system.mapper.AdminUserMapper;
import com.yunshu.zhixue.modules.system.mapper.PermissionMapper;
import com.yunshu.zhixue.modules.system.mapper.RoleMapper;
import com.yunshu.zhixue.modules.system.mapper.RolePermissionMapper;
import com.yunshu.zhixue.security.AccountLoader;
import com.yunshu.zhixue.security.LoginUser;
import com.yunshu.zhixue.security.SecurityConstants;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 管理端账号装载（04 §2.8 X9）：按 admin_user.id 装载「状态 + role.code + 叶子权限码」。
 *
 * <p>权限按请求查库，保证账号禁用、角色/权限调整立即生效；超管直接返回全部叶子权限码。
 */
@Component
@RequiredArgsConstructor
public class AdminAccountLoader implements AccountLoader {

    private final AdminUserMapper adminUserMapper;
    private final RoleMapper roleMapper;
    private final PermissionMapper permissionMapper;
    private final RolePermissionMapper rolePermissionMapper;

    @Override
    public String aud() {
        return SecurityConstants.AUD_ADMIN;
    }

    @Override
    public Optional<LoginUser> load(Long accountId) {
        AdminUser user = adminUserMapper.selectById(accountId);
        if (user == null || user.getStatus() == null || user.getStatus() != 1) {
            return Optional.empty();
        }
        Role role = roleMapper.selectById(user.getRoleId());
        if (role == null) {
            return Optional.empty();
        }
        Set<String> permissions = SecurityConstants.ROLE_SUPER_ADMIN.equals(role.getCode())
                ? allLeafCodes()
                : leafCodesOfRole(role.getId());
        return Optional.of(LoginUser.builder()
                .id(user.getId())
                .account(user.getUsername())
                .aud(SecurityConstants.AUD_ADMIN)
                .roleCode(role.getCode())
                .permissions(permissions)
                .build());
    }

    /** 全部叶子权限码（type=2），超管用 */
    private Set<String> allLeafCodes() {
        return permissionMapper.selectList(Wrappers.<Permission>lambdaQuery()
                        .eq(Permission::getType, 2))
                .stream().map(Permission::getCode).collect(Collectors.toCollection(HashSet::new));
    }

    /** 角色经 role_permission 授权的叶子权限码 */
    private Set<String> leafCodesOfRole(Long roleId) {
        List<Long> permissionIds = rolePermissionMapper.selectList(Wrappers.lambdaQuery(
                        com.yunshu.zhixue.modules.system.entity.RolePermission.class)
                        .eq(com.yunshu.zhixue.modules.system.entity.RolePermission::getRoleId, roleId))
                .stream().map(com.yunshu.zhixue.modules.system.entity.RolePermission::getPermissionId).toList();
        if (permissionIds.isEmpty()) {
            return new HashSet<>();
        }
        return permissionMapper.selectBatchIds(permissionIds).stream()
                .filter(p -> p.getType() != null && p.getType() == 2)
                .map(Permission::getCode)
                .collect(Collectors.toCollection(HashSet::new));
    }
}
