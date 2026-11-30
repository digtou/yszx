package com.yunshu.zhixue.modules.system.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.yunshu.zhixue.common.exception.BizException;
import com.yunshu.zhixue.common.exception.ErrorCode;
import com.yunshu.zhixue.modules.system.dto.PermissionTreeResponse;
import com.yunshu.zhixue.modules.system.dto.RoleCardResponse;
import com.yunshu.zhixue.modules.system.dto.RoleCreateRequest;
import com.yunshu.zhixue.modules.system.dto.RolePermissionsSaveRequest;
import com.yunshu.zhixue.modules.system.entity.Permission;
import com.yunshu.zhixue.modules.system.entity.Role;
import com.yunshu.zhixue.modules.system.entity.RolePermission;
import com.yunshu.zhixue.modules.system.mapper.AdminUserMapper;
import com.yunshu.zhixue.modules.system.mapper.PermissionMapper;
import com.yunshu.zhixue.modules.system.mapper.RoleMapper;
import com.yunshu.zhixue.modules.system.mapper.RolePermissionMapper;
import com.yunshu.zhixue.security.SecurityConstants;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 角色权限服务（04 §5.10 A-L01~A-L05，仅超管）。
 *
 * <p>授权保存为全量覆盖（先删后插单事务），组节点行按「组内至少一个叶子被授权」自动补齐/移除（X5）。
 */
@Service
@RequiredArgsConstructor
public class RoleService {

    private final RoleMapper roleMapper;
    private final PermissionMapper permissionMapper;
    private final RolePermissionMapper rolePermissionMapper;
    private final AdminUserMapper adminUserMapper;

    /** 角色卡片列表（A-L01）：全量返回，含用户数与叶子权限码 */
    public List<RoleCardResponse> list() {
        List<Role> roles = roleMapper.selectList(Wrappers.<Role>lambdaQuery().orderByAsc(Role::getId));
        Map<Long, Long> userCounts = roleMapper.countUsersGroupByRole().stream()
                .collect(Collectors.toMap(RoleMapper.RoleUserCount::roleId, RoleMapper.RoleUserCount::cnt));
        Map<Long, List<String>> leafCodesByRole = loadLeafCodesByRole();
        List<RoleCardResponse> cards = new ArrayList<>(roles.size());
        for (Role role : roles) {
            boolean isSuper = SecurityConstants.ROLE_SUPER_ADMIN.equals(role.getCode());
            cards.add(new RoleCardResponse(
                    role.getId(), role.getName(), role.getCode(), role.getDescription(),
                    userCounts.getOrDefault(role.getId(), 0L), isSuper,
                    leafCodesByRole.getOrDefault(role.getId(), List.of())));
        }
        return cards;
    }

    /** 新增角色（A-L02）：编码唯一（含逻辑删除行） */
    @Transactional
    public void create(RoleCreateRequest request) {
        if (roleMapper.countAnyByCode(request.code()) > 0) {
            throw BizException.of(ErrorCode.NAME_DUPLICATED, "角色编码已存在");
        }
        Role role = new Role();
        role.setName(request.name());
        role.setCode(request.code());
        role.setDescription(request.description());
        roleMapper.insert(role);
    }

    /** 删除角色（A-L03）：下有用户 30003；超管角色不可删 30004 */
    @Transactional
    public void deleteRole(Long id) {
        Role role = requireRole(id);
        if (SecurityConstants.ROLE_SUPER_ADMIN.equals(role.getCode())) {
            throw BizException.of(ErrorCode.BUILTIN_PROTECTED, "超级管理员角色不可删除");
        }
        Long userCount = adminUserMapper.selectCount(Wrappers.<com.yunshu.zhixue.modules.system.entity.AdminUser>lambdaQuery()
                .eq(com.yunshu.zhixue.modules.system.entity.AdminUser::getRoleId, id));
        if (userCount != null && userCount > 0) {
            throw BizException.of(ErrorCode.ROLE_IN_USE);
        }
        roleMapper.deleteById(id);
        // 授权关系随角色物理清理（role_permission 无逻辑删除）
        rolePermissionMapper.delete(Wrappers.<RolePermission>lambdaQuery()
                .eq(RolePermission::getRoleId, id));
    }

    /** 权限树（A-L04）：9 组 33 叶子；roleId 缺省时 checked 全 false */
    public PermissionTreeResponse permissionTree(Long roleId) {
        List<Permission> all = permissionMapper.selectList(Wrappers.<Permission>lambdaQuery()
                .orderByAsc(Permission::getSortOrder));
        Set<Long> grantedLeafIds = roleId == null ? Set.of() : new HashSet<>(
                rolePermissionMapper.selectList(Wrappers.<RolePermission>lambdaQuery()
                                .eq(RolePermission::getRoleId, roleId)).stream()
                        .map(RolePermission::getPermissionId).toList());

        Map<Long, PermissionTreeResponse.GroupNode> groups = new LinkedHashMap<>();
        for (Permission p : all) {
            if (p.getType() != null && p.getType() == 1) {
                groups.put(p.getId(), new PermissionTreeResponse.GroupNode(
                        p.getId(), p.getName(), p.getCode(), new ArrayList<>()));
            }
        }
        for (Permission p : all) {
            if (p.getType() != null && p.getType() == 2 && p.getParentId() != null) {
                PermissionTreeResponse.GroupNode group = groups.get(p.getParentId());
                if (group != null) {
                    group.permissions().add(new PermissionTreeResponse.LeafNode(
                            p.getId(), p.getName(), p.getCode(), grantedLeafIds.contains(p.getId())));
                }
            }
        }
        return new PermissionTreeResponse(new ArrayList<>(groups.values()));
    }

    /** 保存角色权限（A-L05）：全量覆盖 + 组节点自动补齐/移除（X5） */
    @Transactional
    public void savePermissions(Long roleId, RolePermissionsSaveRequest request) {
        Role role = requireRole(roleId);
        if (SecurityConstants.ROLE_SUPER_ADMIN.equals(role.getCode())) {
            throw BizException.of(ErrorCode.BUILTIN_PROTECTED, "超级管理员角色权限不可编辑");
        }
        List<Permission> leaves = permissionMapper.selectList(Wrappers.<Permission>lambdaQuery()
                .eq(Permission::getType, 2));
        Map<Long, Permission> leafById = leaves.stream()
                .collect(Collectors.toMap(Permission::getId, p -> p));

        List<Long> requested = request.permissionIds() == null ? List.of() : request.permissionIds().stream()
                .filter(Objects::nonNull).distinct().toList();
        for (Long permissionId : requested) {
            if (!leafById.containsKey(permissionId)) {
                throw BizException.of(ErrorCode.PERMISSION_SAVE_FAILED, "存在非法权限项");
            }
        }

        try {
            rolePermissionMapper.delete(Wrappers.<RolePermission>lambdaQuery()
                    .eq(RolePermission::getRoleId, roleId));
            Set<Long> groupIds = new HashSet<>();
            for (Long permissionId : requested) {
                insertGrant(roleId, permissionId);
                groupIds.add(leafById.get(permissionId).getParentId());
            }
            // 组节点行 = 至少一个叶子被授权的组（X5）
            for (Long groupId : groupIds) {
                if (groupId != null) {
                    insertGrant(roleId, groupId);
                }
            }
        } catch (BizException e) {
            throw e;
        } catch (Exception e) {
            throw BizException.of(ErrorCode.PERMISSION_SAVE_FAILED);
        }
    }

    // ---------- 私有辅助 ----------

    private Role requireRole(Long id) {
        Role role = roleMapper.selectById(id);
        if (role == null) {
            throw BizException.of(ErrorCode.NOT_FOUND, "角色不存在");
        }
        return role;
    }

    private void insertGrant(Long roleId, Long permissionId) {
        RolePermission row = new RolePermission();
        row.setRoleId(roleId);
        row.setPermissionId(permissionId);
        rolePermissionMapper.insert(row);
    }

    /** 批量装载各角色的叶子权限码（2 次查询，避免 N+1） */
    private Map<Long, List<String>> loadLeafCodesByRole() {
        List<RolePermission> grants = rolePermissionMapper.selectList(Wrappers.emptyWrapper());
        if (grants.isEmpty()) {
            return Map.of();
        }
        Set<Long> allIds = grants.stream().map(RolePermission::getPermissionId)
                .collect(Collectors.toSet());
        Map<Long, Permission> permById = permissionMapper.selectBatchIds(allIds).stream()
                .filter(p -> p.getType() != null && p.getType() == 2)
                .collect(Collectors.toMap(Permission::getId, p -> p));
        Map<Long, List<String>> result = new HashMap<>();
        for (RolePermission grant : grants) {
            Permission perm = permById.get(grant.getPermissionId());
            if (perm != null) {
                result.computeIfAbsent(grant.getRoleId(), k -> new ArrayList<>()).add(perm.getCode());
            }
        }
        result.values().forEach(list -> list.sort(Comparator.naturalOrder()));
        return result;
    }
}
