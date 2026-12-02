package com.yunshu.zhixue.modules.student.controller.admin;

import com.yunshu.zhixue.common.response.ApiResponse;
import com.yunshu.zhixue.common.response.PageResult;
import com.yunshu.zhixue.modules.stats.dto.InterviewRecordRow;
import com.yunshu.zhixue.modules.student.dto.BatchIdsRequest;
import com.yunshu.zhixue.modules.student.dto.BatchStatusRequest;
import com.yunshu.zhixue.modules.student.dto.StudentDetailResponse;
import com.yunshu.zhixue.modules.student.dto.StudentRow;
import com.yunshu.zhixue.modules.student.dto.StudentStatusRequest;
import com.yunshu.zhixue.modules.student.service.StudentService;
import com.yunshu.zhixue.security.RequirePermission;
import com.yunshu.zhixue.support.log.OperationLog;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

/**
 * 学员管理接口（04 §5.8 A-U01~A-U08）。
 *
 * <p>权限点 student:view/edit/delete（D4-5：禁用→edit、导出→view）。
 * 管理端手机号一律完整 11 位返回（注 1，不脱敏）；查询类不埋点（注 4）。
 */
@RestController
@RequestMapping("/api/admin/v1/students")
@RequiredArgsConstructor
public class AdminStudentController {

    private final StudentService studentService;

    /** A-U01 学员列表（昵称/手机号模糊 + 状态筛选，统计按当前页批量聚合） */
    @GetMapping
    @RequirePermission("student:view")
    public ApiResponse<PageResult<StudentRow>> list(
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) Integer status,
            @RequestParam(required = false) Long page,
            @RequestParam(required = false) Long pageSize) {
        return ApiResponse.ok(studentService.list(keyword, status, page, pageSize));
    }

    /** A-U02 启用/禁用（只翻转 status，既有令牌下次请求即失效，注 3） */
    @PutMapping("/{id}/status")
    @RequirePermission("student:edit")
    @OperationLog(value = "禁用启用", targetType = "学员", targetName = "#id")
    public ApiResponse<Void> updateStatus(@PathVariable Long id,
                                          @Valid @RequestBody StudentStatusRequest request) {
        studentService.updateStatus(id, request.status());
        return ApiResponse.ok();
    }

    /** A-U03 批量启用/禁用（部分 id 不存在或已删除 → 10003） */
    @PutMapping("/batch-status")
    @RequirePermission("student:edit")
    @OperationLog(value = "禁用启用", targetType = "学员",
            targetName = "#request.ids().size() + ' 个学员'")
    public ApiResponse<Void> batchStatus(@Valid @RequestBody BatchStatusRequest request) {
        studentService.batchStatus(request);
        return ApiResponse.ok();
    }

    /** A-U04 删除学员（逻辑删除，练习/面试明细保留） */
    @DeleteMapping("/{id}")
    @RequirePermission("student:delete")
    @OperationLog(value = "删除", targetType = "学员", targetName = "#id")
    public ApiResponse<Void> delete(@PathVariable Long id) {
        studentService.delete(id);
        return ApiResponse.ok();
    }

    /** A-U05 批量删除（前端二次确认） */
    @DeleteMapping("/batch")
    @RequirePermission("student:delete")
    @OperationLog(value = "删除", targetType = "学员",
            targetName = "#request.ids().size() + ' 个学员'")
    public ApiResponse<Void> batchDelete(@Valid @RequestBody BatchIdsRequest request) {
        studentService.batchDelete(request);
        return ApiResponse.ok();
    }

    /** A-U06 学员详情 + 学习统计 */
    @GetMapping("/{id}/detail")
    @RequirePermission("student:view")
    public ApiResponse<StudentDetailResponse> detail(@PathVariable Long id) {
        return ApiResponse.ok(studentService.detail(id));
    }

    /** A-U07 该学员 AI 面试记录（弹窗内分页，默认 5 条/页） */
    @GetMapping("/{id}/interviews")
    @RequirePermission("student:view")
    public ApiResponse<PageResult<InterviewRecordRow>> interviews(
            @PathVariable Long id,
            @RequestParam(required = false) Long page,
            @RequestParam(required = false) Long pageSize) {
        return ApiResponse.ok(studentService.interviews(id, page, pageSize));
    }

    /** A-U08 导出学员列表（同步 Excel 下载流，复用 A-U01 筛选、不分页） */
    @GetMapping("/export")
    @RequirePermission("student:view")
    @OperationLog(value = "导出", targetType = "学员", targetName = "全部学员")
    public ResponseEntity<byte[]> export(
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) Integer status) {
        byte[] body = studentService.export(keyword, status);
        String filename = "学员列表_" + LocalDateTime.now()
                .format(DateTimeFormatter.ofPattern("yyyyMMddHHmmss")) + ".xlsx";
        String encoded = URLEncoder.encode(filename, StandardCharsets.UTF_8)
                .replace("+", "%20");
        return ResponseEntity.ok()
                .contentType(new MediaType("application",
                        "vnd.openxmlformats-officedocument.spreadsheetml.sheet"))
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        "attachment; filename*=UTF-8''" + encoded)
                .body(body);
    }
}
