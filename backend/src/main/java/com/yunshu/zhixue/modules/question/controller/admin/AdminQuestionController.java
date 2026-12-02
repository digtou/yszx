package com.yunshu.zhixue.modules.question.controller.admin;

import com.yunshu.zhixue.common.response.ApiResponse;
import com.yunshu.zhixue.common.response.PageResult;
import com.yunshu.zhixue.modules.question.dto.AuditRequest;
import com.yunshu.zhixue.modules.question.dto.BatchIdsRequest;
import com.yunshu.zhixue.modules.question.dto.BatchStatusRequest;
import com.yunshu.zhixue.modules.question.dto.BatchStatusResponse;
import com.yunshu.zhixue.modules.question.dto.ImportConfirmResponse;
import com.yunshu.zhixue.modules.question.dto.ImportPreviewResponse;
import com.yunshu.zhixue.modules.question.dto.QuestionDetailResponse;
import com.yunshu.zhixue.modules.question.dto.QuestionRow;
import com.yunshu.zhixue.modules.question.dto.QuestionSaveRequest;
import com.yunshu.zhixue.modules.question.dto.QuestionStatsResponse;
import com.yunshu.zhixue.modules.question.dto.StatusActionRequest;
import com.yunshu.zhixue.modules.question.service.QuestionImportService;
import com.yunshu.zhixue.modules.question.service.QuestionService;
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
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

/**
 * 题库管理接口（04 §5.5 A-Q01~A-Q15）。
 *
 * <p>权限点 question:view/add/edit/delete/import/export/audit；
 * 上下架/重新提交随 question:edit（附录 A）。状态机见附录 D。
 */
@RestController
@RequestMapping("/api/admin/v1/questions")
@RequiredArgsConstructor
public class AdminQuestionController {

    private final QuestionService questionService;
    private final QuestionImportService questionImportService;

    /** A-Q01 统计卡 7 + 阶段字典（D4-14） */
    @GetMapping("/stats")
    @RequirePermission("question:view")
    public ApiResponse<QuestionStatsResponse> stats() {
        return ApiResponse.ok(questionService.stats());
    }

    /** A-Q02 题目列表（分页） */
    @GetMapping
    @RequirePermission("question:view")
    public ApiResponse<PageResult<QuestionRow>> list(
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) Long subjectId,
            @RequestParam(required = false) Long stageId,
            @RequestParam(required = false) Integer type,
            @RequestParam(required = false) Integer difficulty,
            @RequestParam(required = false) Integer status,
            @RequestParam(required = false) Long page,
            @RequestParam(required = false) Long pageSize) {
        return ApiResponse.ok(questionService.list(keyword, subjectId, stageId,
                type, difficulty, status, page, pageSize));
    }

    /** A-Q03 题目详情（含选项/答案/解析/答题统计） */
    @GetMapping("/{id}")
    @RequirePermission("question:view")
    public ApiResponse<QuestionDetailResponse> detail(@PathVariable Long id) {
        return ApiResponse.ok(questionService.detail(id));
    }

    /** A-Q04 新增题目（初始状态「待审核」） */
    @PostMapping
    @RequirePermission("question:add")
    @OperationLog(value = "新增", targetType = "题目", targetName = "#id")
    public ApiResponse<Void> create(@Valid @RequestBody QuestionSaveRequest request) {
        questionService.create(request);
        return ApiResponse.ok();
    }

    /** A-Q05 编辑题目（全量覆盖，保持原状态） */
    @PutMapping("/{id}")
    @RequirePermission("question:edit")
    @OperationLog(value = "修改", targetType = "题目", targetName = "#id")
    public ApiResponse<Void> update(@PathVariable Long id,
                                    @Valid @RequestBody QuestionSaveRequest request) {
        questionService.update(id, request);
        return ApiResponse.ok();
    }

    /** A-Q06 删除题目（逻辑删除，不因引用阻断） */
    @DeleteMapping("/{id}")
    @RequirePermission("question:delete")
    @OperationLog(value = "删除", targetType = "题目", targetName = "#id")
    public ApiResponse<Void> delete(@PathVariable Long id) {
        questionService.delete(id);
        return ApiResponse.ok();
    }

    /** A-Q07 审核：通过→已上架；不通过→已驳回（原因必填） */
    @PostMapping("/{id}/audit")
    @RequirePermission("question:audit")
    @OperationLog(value = "修改", targetType = "题目", targetName = "'审核题目 ' + #id")
    public ApiResponse<Void> audit(@PathVariable Long id,
                                   @Valid @RequestBody AuditRequest request) {
        questionService.audit(id, request);
        return ApiResponse.ok();
    }

    /** A-Q08 上架/下架（on=已下架→待审核；off=已上架→已下架） */
    @PostMapping("/{id}/status")
    @RequirePermission("question:edit")
    @OperationLog(value = "禁用启用", targetType = "题目", targetName = "#id")
    public ApiResponse<Void> updateStatus(@PathVariable Long id,
                                          @Valid @RequestBody StatusActionRequest request) {
        questionService.updateStatus(id, request.action());
        return ApiResponse.ok();
    }

    /** A-Q09 重新提交（已驳回→待审核，清空驳回原因） */
    @PostMapping("/{id}/resubmit")
    @RequirePermission("question:edit")
    @OperationLog(value = "修改", targetType = "题目", targetName = "'重新提交 ' + #id")
    public ApiResponse<Void> resubmit(@PathVariable Long id) {
        questionService.resubmit(id);
        return ApiResponse.ok();
    }

    /** A-Q10 批量上下架（仅可流转行执行，跳过不报错） */
    @PostMapping("/batch-status")
    @RequirePermission("question:edit")
    @OperationLog(value = "禁用启用", targetType = "题目",
            targetName = "#request.ids().size() + ' 道题目'")
    public ApiResponse<BatchStatusResponse> batchStatus(
            @Valid @RequestBody BatchStatusRequest request) {
        return ApiResponse.ok(questionService.batchStatus(request));
    }

    /** A-Q11 批量删除（逻辑删除） */
    @DeleteMapping("/batch")
    @RequirePermission("question:delete")
    @OperationLog(value = "删除", targetType = "题目",
            targetName = "#request.ids().size() + ' 道题目'")
    public ApiResponse<Void> batchDelete(@Valid @RequestBody BatchIdsRequest request) {
        questionService.batchDelete(request);
        return ApiResponse.ok();
    }

    /** A-Q12 批量导入①：上传 Excel 预览（任一行无效 → 30005 整份拒绝） */
    @PostMapping("/import/preview")
    @RequirePermission("question:import")
    public ApiResponse<ImportPreviewResponse> importPreview(
            @RequestParam("file") MultipartFile file) {
        return ApiResponse.ok(questionImportService.preview(file));
    }

    /** A-Q13 批量导入②：按预览 token 入库（status=待审核，记汇总日志） */
    @PostMapping("/import/confirm")
    @RequirePermission("question:import")
    public ApiResponse<ImportConfirmResponse> importConfirm(@RequestBody ImportConfirmBody body) {
        return ApiResponse.ok(questionImportService.confirm(body.previewToken()));
    }

    /** A-Q14 下载导入模板（13 列 + 4 题型示例行） */
    @GetMapping("/import/template")
    @RequirePermission("question:import")
    public ResponseEntity<byte[]> importTemplate() {
        byte[] body = questionImportService.buildTemplate();
        return xlsxResponse("question_import_template.xlsx", body);
    }

    /** A-Q15 导出题目（同步下载流，≤1 万行，列结构与导入一致可回灌） */
    @GetMapping("/export")
    @RequirePermission("question:export")
    @OperationLog(value = "导出", targetType = "题目", targetName = "题目 Excel")
    public ResponseEntity<byte[]> export(
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) Long subjectId,
            @RequestParam(required = false) Long stageId,
            @RequestParam(required = false) Integer type,
            @RequestParam(required = false) Integer difficulty,
            @RequestParam(required = false) Integer status) {
        byte[] body = questionImportService.export(keyword, subjectId, stageId,
                type, difficulty, status);
        String filename = "questions_export_"
                + LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMddHHmmss")) + ".xlsx";
        return xlsxResponse(filename, body);
    }

    /** 导入确认入参（token 从请求体携带，不入 URL，api-rules §2.5） */
    record ImportConfirmBody(String previewToken) {
    }

    private static ResponseEntity<byte[]> xlsxResponse(String filename, byte[] body) {
        String encoded = URLEncoder.encode(filename, StandardCharsets.UTF_8)
                .replace("+", "%20");
        return ResponseEntity.ok()
                .contentType(new MediaType("application", "vnd.openxmlformats-officedocument.spreadsheetml.sheet"))
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename*=UTF-8''" + encoded)
                .body(body);
    }
}
