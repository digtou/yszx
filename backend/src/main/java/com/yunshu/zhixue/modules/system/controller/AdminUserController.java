package com.yunshu.zhixue.modules.system.controller;

import com.yunshu.zhixue.common.response.ApiResponse;
import com.yunshu.zhixue.common.response.PageResult;
import com.yunshu.zhixue.modules.system.dto.ResetPasswordResponse;
import com.yunshu.zhixue.modules.system.dto.RoleOptionResponse;
import com.yunshu.zhixue.modules.system.dto.UserBatchStatusRequest;
import com.yunshu.zhixue.modules.system.dto.UserCreateRequest;
import com.yunshu.zhixue.modules.system.dto.UserDetailResponse;
import com.yunshu.zhixue.modules.system.dto.UserRow;
import com.yunshu.zhixue.modules.system.dto.UserUpdateRequest;
import com.yunshu.zhixue.modules.system.service.UserService;
import com.yunshu.zhixue.security.RequirePermission;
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
 * 后台用户管理接口（04 §5.9 A-M01~A-M09）。
 */
@RestController
@RequestMapping("/api/admin/v1/users")
@RequiredArgsConstructor
public class AdminUserController {

    private final UserService userService;

    /** A-M01 用户列表 */
    @GetMapping
    @RequirePermission("user:view")
    public ApiResponse<PageResult<UserRow>> list(
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) Long roleId,
            @RequestParam(required = false) Integer status,
            @RequestParam(required = false) Long page,
            @RequestParam(required = false) Long pageSize) {
        return ApiResponse.ok(userService.list(keyword, roleId, status, page, pageSize));
    }

    /** A-M02 新增用户 */
    @PostMapping
    @RequirePermission("user:add")
    @OperationLog(value = "新增", targetType = "后台用户", targetName = "#request.username()")
    public ApiResponse<Void> create(@Valid @RequestBody UserCreateRequest request) {
        userService.create(request);
        return ApiResponse.ok();
    }

    /** A-M03 编辑用户 */
    @PutMapping("/{id}")
    @RequirePermission("user:edit")
    @OperationLog(value = "修改", targetType = "后台用户", targetName = "#request.username()")
    public ApiResponse<Void> update(@PathVariable Long id,
                                    @Valid @RequestBody UserUpdateRequest request) {
        userService.update(id, request);
        return ApiResponse.ok();
    }

    /** A-M04 批量启用/禁用 */
    @PutMapping("/batch-status")
    @RequirePermission("user:edit")
    @OperationLog(value = "禁用启用", targetType = "后台用户",
            targetName = "#request.ids().size() + ' 个后台用户'")
    public ApiResponse<Void> batchStatus(@Valid @RequestBody UserBatchStatusRequest request) {
        userService.batchStatus(request);
        return ApiResponse.ok();
    }

    /** A-M05 删除用户 */
    @DeleteMapping("/{id}")
    @RequirePermission("user:disable")
    @OperationLog(value = "删除", targetType = "后台用户", targetName = "#id")
    public ApiResponse<Void> delete(@PathVariable Long id) {
        userService.delete(id);
        return ApiResponse.ok();
    }

    /** A-M06 批量删除 */
    @DeleteMapping("/batch")
    @RequirePermission("user:disable")
    @OperationLog(value = "删除", targetType = "后台用户",
            targetName = "#ids.size() + ' 个后台用户'")
    public ApiResponse<Void> batchDelete(@RequestBody List<Long> ids) {
        userService.batchDelete(ids);
        return ApiResponse.ok();
    }

    /** A-M07 重置密码（回传明文默认密码一次） */
    @PostMapping("/{id}/reset-password")
    @RequirePermission("user:edit")
    @OperationLog(value = "修改", targetType = "后台用户", targetName = "#id")
    public ApiResponse<ResetPasswordResponse> resetPassword(@PathVariable Long id) {
        return ApiResponse.ok(userService.resetPassword(id));
    }

    /** A-M08 用户详情 + 最近操作 */
    @GetMapping("/{id}/detail")
    @RequirePermission("user:view")
    public ApiResponse<UserDetailResponse> detail(@PathVariable Long id) {
        return ApiResponse.ok(userService.detail(id));
    }

    /** A-M09 角色下拉选项（排除超管） */
    @GetMapping("/role-options")
    @RequirePermission("user:view")
    public ApiResponse<List<RoleOptionResponse>> roleOptions() {
        return ApiResponse.ok(userService.roleOptions());
    }
}
