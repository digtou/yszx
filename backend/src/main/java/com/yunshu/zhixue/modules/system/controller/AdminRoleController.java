package com.yunshu.zhixue.modules.system.controller;

import com.yunshu.zhixue.common.exception.BizException;
import com.yunshu.zhixue.common.exception.ErrorCode;
import com.yunshu.zhixue.common.response.ApiResponse;
import com.yunshu.zhixue.modules.system.dto.PermissionTreeResponse;
import com.yunshu.zhixue.modules.system.dto.RoleCardResponse;
import com.yunshu.zhixue.modules.system.dto.RoleCreateRequest;
import com.yunshu.zhixue.modules.system.dto.RolePermissionsSaveRequest;
import com.yunshu.zhixue.modules.system.service.RoleService;
import com.yunshu.zhixue.security.CurrentUser;
import com.yunshu.zhixue.security.LoginUser;
import com.yunshu.zhixue.support.log.OperationLog;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 角色权限接口（04 §5.10 A-L01~A-L05）：不设权限码，仅超管可访问（D4-5）。
 */
@RestController
@RequestMapping("/api/admin/v1")
@RequiredArgsConstructor
public class AdminRoleController {

    private final RoleService roleService;

    /** A-L01 角色卡片列表（全量、不分页） */
    @GetMapping("/roles")
    public ApiResponse<List<RoleCardResponse>> list() {
        requireSuperAdmin();
        return ApiResponse.ok(roleService.list());
    }

    /** A-L02 新增角色 */
    @PostMapping("/roles")
    @OperationLog(value = "新增", targetType = "角色", targetName = "#request.name()")
    public ApiResponse<Void> create(@Valid @RequestBody RoleCreateRequest request) {
        requireSuperAdmin();
        roleService.create(request);
        return ApiResponse.ok();
    }

    /** A-L03 删除角色 */
    @DeleteMapping("/roles/{id}")
    @OperationLog(value = "删除", targetType = "角色", targetName = "#id")
    public ApiResponse<Void> deleteRole(@PathVariable Long id) {
        requireSuperAdmin();
        roleService.deleteRole(id);
        return ApiResponse.ok();
    }

    /** A-L04 权限树（含已勾选状态；roleId 缺省全 false） */
    @GetMapping("/permissions/tree")
    public ApiResponse<PermissionTreeResponse> permissionTree(
            @RequestParam(required = false) Long roleId) {
        requireSuperAdmin();
        return ApiResponse.ok(roleService.permissionTree(roleId));
    }

    /** A-L05 保存角色权限（全量覆盖） */
    @PutMapping("/roles/{id}/permissions")
    @OperationLog(value = "修改", targetType = "权限", targetName = "#id")
    public ApiResponse<Void> savePermissions(@PathVariable Long id,
                                             @Valid @RequestBody RolePermissionsSaveRequest request) {
        requireSuperAdmin();
        roleService.savePermissions(id, request);
        return ApiResponse.ok();
    }

    /** 仅超管（role.code = super_admin），无权限码（04 §2.8） */
    private void requireSuperAdmin() {
        LoginUser user = CurrentUser.require();
        if (!user.isSuperAdmin()) {
            throw BizException.of(ErrorCode.FORBIDDEN);
        }
    }
}
