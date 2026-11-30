package com.yunshu.zhixue.modules.system.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.yunshu.zhixue.common.constant.AppConstants;
import com.yunshu.zhixue.common.exception.BizException;
import com.yunshu.zhixue.common.exception.ErrorCode;
import com.yunshu.zhixue.common.response.PageResult;
import com.yunshu.zhixue.common.util.TimeUtil;
import com.yunshu.zhixue.modules.system.dto.ResetPasswordResponse;
import com.yunshu.zhixue.modules.system.dto.RoleOptionResponse;
import com.yunshu.zhixue.modules.system.dto.UserBatchStatusRequest;
import com.yunshu.zhixue.modules.system.dto.UserCreateRequest;
import com.yunshu.zhixue.modules.system.dto.UserDetailResponse;
import com.yunshu.zhixue.modules.system.dto.UserRow;
import com.yunshu.zhixue.modules.system.dto.UserUpdateRequest;
import com.yunshu.zhixue.modules.system.entity.AdminUser;
import com.yunshu.zhixue.modules.system.entity.OperationLog;
import com.yunshu.zhixue.modules.system.entity.Role;
import com.yunshu.zhixue.modules.system.mapper.AdminUserMapper;
import com.yunshu.zhixue.modules.system.mapper.OperationLogMapper;
import com.yunshu.zhixue.modules.system.mapper.RoleMapper;
import com.yunshu.zhixue.security.SecurityConstants;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * 后台用户服务（04 §5.9 A-M01~A-M09）。
 *
 * <p>关键约束：用户名/手机号唯一（含逻辑删除行，30001/30002）；角色不可为超管；
 * 内置账号角色只读、不可删；任何管理员不得对自己禁用/删除（X6）。
 */
@Service
@RequiredArgsConstructor
public class UserService {

    private final AdminUserMapper adminUserMapper;
    private final RoleMapper roleMapper;
    private final OperationLogMapper operationLogMapper;
    private final PasswordEncoder passwordEncoder;
    private final SystemSettingService settingService;

    @Value("${app.default-password:}")
    private String defaultPassword;

    /** 用户列表（A-M01） */
    public PageResult<UserRow> list(String keyword, Long roleId, Integer status,
                                    Long page, Long pageSize) {
        long safePage = page == null || page < 1 ? AppConstants.DEFAULT_PAGE : page;
        long safeSize = pageSize == null || pageSize < 1 ? AppConstants.DEFAULT_PAGE_SIZE
                : Math.min(pageSize, AppConstants.MAX_PAGE_SIZE);

        LambdaQueryWrapper<AdminUser> wrapper = Wrappers.<AdminUser>lambdaQuery();
        if (keyword != null && !keyword.isBlank()) {
            String like = keyword.trim();
            wrapper.and(w -> w.like(AdminUser::getUsername, like).or().like(AdminUser::getMobile, like));
        }
        if (roleId != null) {
            wrapper.eq(AdminUser::getRoleId, roleId);
        }
        if (status != null) {
            wrapper.eq(AdminUser::getStatus, status);
        }
        wrapper.orderByDesc(AdminUser::getId);

        Page<AdminUser> result = adminUserMapper.selectPage(new Page<>(safePage, safeSize), wrapper);
        Map<Long, Role> rolesById = loadRolesById();
        List<UserRow> rows = result.getRecords().stream()
                .map(user -> toRow(user, rolesById.get(user.getRoleId())))
                .toList();
        return PageResult.of(rows, result.getTotal(), safePage, safeSize);
    }

    /** 新增用户（A-M02） */
    @Transactional
    public void create(UserCreateRequest request) {
        if (adminUserMapper.countAnyByUsername(request.username(), null) > 0) {
            throw BizException.of(ErrorCode.NAME_DUPLICATED, "用户名已存在");
        }
        if (adminUserMapper.countAnyByMobile(request.mobile(), null) > 0) {
            throw BizException.of(ErrorCode.MOBILE_DUPLICATED);
        }
        Role role = requireAssignableRole(request.roleId());

        AdminUser user = new AdminUser();
        user.setUsername(request.username());
        user.setMobile(request.mobile());
        user.setEmail(request.email());
        user.setRoleId(role.getId());
        user.setPasswordHash(passwordEncoder.encode(request.password()));
        user.setStatus(request.status());
        user.setIsBuiltin(0);
        adminUserMapper.insert(user);
    }

    /** 编辑用户（A-M03）：内置账号角色只读；不可将当前登录账号置为禁用 */
    @Transactional
    public void update(Long id, UserUpdateRequest request) {
        AdminUser user = requireUser(id);
        if (adminUserMapper.countAnyByUsername(request.username(), id) > 0) {
            throw BizException.of(ErrorCode.NAME_DUPLICATED, "用户名已存在");
        }
        if (adminUserMapper.countAnyByMobile(request.mobile(), id) > 0) {
            throw BizException.of(ErrorCode.MOBILE_DUPLICATED);
        }
        Role role = requireAssignableRole(request.roleId());
        if (isBuiltin(user) && !role.getId().equals(user.getRoleId())) {
            throw BizException.of(ErrorCode.BUILTIN_PROTECTED, "内置账号角色只读");
        }
        if (request.status() == 0 && id.equals(currentUserId())) {
            throw BizException.of(ErrorCode.BUILTIN_PROTECTED, "不能禁用当前登录账号");
        }

        user.setUsername(request.username());
        user.setMobile(request.mobile());
        user.setEmail(request.email());
        user.setRoleId(role.getId());
        user.setStatus(request.status());
        if (request.newPassword() != null && !request.newPassword().isBlank()) {
            user.setPasswordHash(passwordEncoder.encode(request.newPassword()));
        }
        adminUserMapper.updateById(user);
    }

    /** 批量启用/禁用（A-M04）：目标含当前登录账号直接拒绝（X6） */
    @Transactional
    public void batchStatus(UserBatchStatusRequest request) {
        List<Long> ids = request.ids().stream().map(Long::valueOf).distinct().toList();
        if (ids.contains(currentUserId())) {
            throw BizException.of(ErrorCode.BUILTIN_PROTECTED, "不能对当前登录账号执行该操作");
        }
        AdminUser update = new AdminUser();
        update.setStatus(request.status());
        adminUserMapper.update(update, Wrappers.<AdminUser>lambdaQuery().in(AdminUser::getId, ids));
    }

    /** 删除用户（A-M05）：内置账号与当前登录账号不可删 */
    @Transactional
    public void delete(Long id) {
        AdminUser user = requireUser(id);
        assertDeletable(user);
        adminUserMapper.deleteById(id);
    }

    /** 批量删除（A-M06）：含内置账号或当前登录账号直接拒绝（X6） */
    @Transactional
    public void batchDelete(List<Long> ids) {
        List<Long> distinctIds = ids.stream().filter(java.util.Objects::nonNull).distinct().toList();
        if (distinctIds.contains(currentUserId())) {
            throw BizException.of(ErrorCode.BUILTIN_PROTECTED, "不能删除当前登录账号");
        }
        List<AdminUser> targets = adminUserMapper.selectBatchIds(distinctIds);
        if (targets.stream().anyMatch(this::isBuiltin)) {
            throw BizException.of(ErrorCode.BUILTIN_PROTECTED, "内置账号不可删除");
        }
        adminUserMapper.deleteBatchIds(distinctIds);
    }

    /** 重置密码（A-M07）：重置为部署期默认密码，明文回传一次 */
    @Transactional
    public ResetPasswordResponse resetPassword(Long id) {
        AdminUser user = requireUser(id);
        if (defaultPassword == null || defaultPassword.isBlank()) {
            throw BizException.of(ErrorCode.INTERNAL_ERROR, "默认密码未配置，无法重置");
        }
        user.setPasswordHash(passwordEncoder.encode(defaultPassword));
        adminUserMapper.updateById(user);
        return new ResetPasswordResponse(defaultPassword);
    }

    /** 用户详情（A-M08）：含默认头像与最近 10 条本人操作 */
    public UserDetailResponse detail(Long id) {
        AdminUser user = requireUser(id);
        Role role = roleMapper.selectById(user.getRoleId());
        List<OperationLog> logs = operationLogMapper.selectList(Wrappers.<OperationLog>lambdaQuery()
                .eq(OperationLog::getUserId, id)
                .orderByDesc(OperationLog::getId)
                .last("LIMIT 10"));
        List<UserDetailResponse.RecentLog> recentLogs = logs.stream()
                .map(l -> new UserDetailResponse.RecentLog(
                        l.getId(), l.getAction(), l.getTargetType(), l.getTargetName(),
                        TimeUtil.toDisplay(l.getCreatedAt())))
                .toList();
        return new UserDetailResponse(
                user.getId(), user.getUsername(), user.getMobile(), user.getEmail(),
                role != null ? role.getId() : null,
                role != null ? role.getName() : null,
                role != null ? role.getCode() : null,
                user.getStatus(), user.getIsBuiltin(),
                TimeUtil.toDisplay(user.getLastLoginAt()),
                TimeUtil.toDisplay(user.getCreatedAt()),
                settingService.defaultAvatarOrNull(),
                recentLogs);
    }

    /** 角色下拉（A-M09）：排除超管角色，全量返回 */
    public List<RoleOptionResponse> roleOptions() {
        return roleMapper.selectList(Wrappers.<Role>lambdaQuery()
                        .ne(Role::getCode, SecurityConstants.ROLE_SUPER_ADMIN)
                        .orderByAsc(Role::getId)).stream()
                .map(r -> new RoleOptionResponse(r.getId(), r.getName(), r.getCode()))
                .toList();
    }

    // ---------- 私有辅助 ----------

    private AdminUser requireUser(Long id) {
        AdminUser user = adminUserMapper.selectById(id);
        if (user == null) {
            throw BizException.of(ErrorCode.NOT_FOUND, "用户不存在");
        }
        return user;
    }

    /** 目标角色须存在且非超管角色（A-M02/A-M03） */
    private Role requireAssignableRole(Long roleId) {
        Role role = roleMapper.selectById(roleId);
        if (role == null) {
            throw BizException.of(ErrorCode.NOT_FOUND, "角色不存在");
        }
        if (SecurityConstants.ROLE_SUPER_ADMIN.equals(role.getCode())) {
            throw BizException.of(ErrorCode.BUILTIN_PROTECTED, "新用户不可分配超级管理员角色");
        }
        return role;
    }

    private void assertDeletable(AdminUser user) {
        if (isBuiltin(user)) {
            throw BizException.of(ErrorCode.BUILTIN_PROTECTED, "内置账号不可删除");
        }
        if (user.getId().equals(currentUserId())) {
            throw BizException.of(ErrorCode.BUILTIN_PROTECTED, "不能删除当前登录账号");
        }
    }

    private boolean isBuiltin(AdminUser user) {
        return user.getIsBuiltin() != null && user.getIsBuiltin() == 1;
    }

    private Long currentUserId() {
        return com.yunshu.zhixue.security.CurrentUser.requireId();
    }

    private Map<Long, Role> loadRolesById() {
        return roleMapper.selectList(Wrappers.emptyWrapper()).stream()
                .collect(Collectors.toMap(Role::getId, Function.identity()));
    }

    private UserRow toRow(AdminUser user, Role role) {
        return new UserRow(
                user.getId(), user.getUsername(), user.getMobile(), user.getEmail(),
                role != null ? role.getId() : null,
                role != null ? role.getName() : null,
                role != null ? role.getCode() : null,
                user.getStatus(), user.getIsBuiltin(),
                TimeUtil.toDisplay(user.getLastLoginAt()),
                TimeUtil.toDisplay(user.getCreatedAt()));
    }
}
