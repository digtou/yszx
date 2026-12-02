package com.yunshu.zhixue.modules.interviewbank.controller.admin;

import com.yunshu.zhixue.common.response.ApiResponse;
import com.yunshu.zhixue.common.response.PageResult;
import com.yunshu.zhixue.modules.interviewbank.dto.InterviewImportConfirmResponse;
import com.yunshu.zhixue.modules.interviewbank.dto.InterviewImportPreviewResponse;
import com.yunshu.zhixue.modules.interviewbank.dto.InterviewQuestionDetailResponse;
import com.yunshu.zhixue.modules.interviewbank.dto.InterviewQuestionRow;
import com.yunshu.zhixue.modules.interviewbank.dto.InterviewQuestionSaveRequest;
import com.yunshu.zhixue.modules.interviewbank.service.InterviewQuestionImportService;
import com.yunshu.zhixue.modules.interviewbank.service.InterviewQuestionService;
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

/**
 * 面试题库管理接口（04 §5.6，本轮落地 8 个：A-I01~A-I05、A-I07、A-I08、A-I15）。
 *
 * <p>权限点 interviewbank:view/edit/delete（录入/编辑/导入随 interviewbank:edit「编辑/导入」）；
 * A-I09 检索测试与 A-I10~A-I13 主题维护本轮暂缓（D4-21），A-I06/A-I14 已下线（D4-17）。
 * 页面「学科」字典复用 A-S02 GET /subjects（D4-22），不新增自有字典接口。
 */
@RestController
@RequestMapping("/api/admin/v1/interview-questions")
@RequiredArgsConstructor
public class AdminInterviewQuestionController {

    private final InterviewQuestionService interviewQuestionService;
    private final InterviewQuestionImportService interviewQuestionImportService;

    /** A-I01 面试题列表（题干/学科/主题模糊/难度/只看未分类筛选） */
    @GetMapping
    @RequirePermission("interviewbank:view")
    public ApiResponse<PageResult<InterviewQuestionRow>> list(
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) Long subjectId,
            @RequestParam(required = false) String topic,
            @RequestParam(required = false) Integer difficulty,
            @RequestParam(required = false) Boolean unclassified,
            @RequestParam(required = false) Long page,
            @RequestParam(required = false) Long pageSize) {
        return ApiResponse.ok(interviewQuestionService.list(keyword, subjectId, topic,
                difficulty, unclassified, page, pageSize));
    }

    /** A-I02 面试题详情（含参考答案与来源信息） */
    @GetMapping("/{id}")
    @RequirePermission("interviewbank:view")
    public ApiResponse<InterviewQuestionDetailResponse> detail(@PathVariable Long id) {
        return ApiResponse.ok(interviewQuestionService.detail(id));
    }

    /** A-I03 手工录入题目（主题自由输入、不比对词表，D4-20）；日志对象名截取题干前 40 字 */
    @PostMapping
    @RequirePermission("interviewbank:edit")
    @OperationLog(value = "新增", targetType = "面试题",
            targetName = "#request.content().length() > 40 ? #request.content().substring(0, 40) : #request.content()")
    public ApiResponse<Void> create(@Valid @RequestBody InterviewQuestionSaveRequest request) {
        interviewQuestionService.create(request);
        return ApiResponse.ok();
    }

    /** A-I04 编辑题目（全量覆盖；来源三字段不变，D4-19）；日志对象名截取题干前 40 字 */
    @PutMapping("/{id}")
    @RequirePermission("interviewbank:edit")
    @OperationLog(value = "修改", targetType = "面试题",
            targetName = "#request.content().length() > 40 ? #request.content().substring(0, 40) : #request.content()")
    public ApiResponse<Void> update(@PathVariable Long id,
                                    @Valid @RequestBody InterviewQuestionSaveRequest request) {
        interviewQuestionService.update(id, request);
        return ApiResponse.ok();
    }

    /** A-I05 删除题目（逻辑删除） */
    @DeleteMapping("/{id}")
    @RequirePermission("interviewbank:delete")
    @OperationLog(value = "删除", targetType = "面试题", targetName = "#id")
    public ApiResponse<Void> delete(@PathVariable Long id) {
        interviewQuestionService.delete(id);
        return ApiResponse.ok();
    }

    /** A-I07 批量导入①：上传 Excel 预览（任一行无效 → 30005 整份拒绝） */
    @PostMapping("/import/preview")
    @RequirePermission("interviewbank:edit")
    public ApiResponse<InterviewImportPreviewResponse> importPreview(
            @RequestParam("file") MultipartFile file) {
        return ApiResponse.ok(interviewQuestionImportService.preview(file));
    }

    /** A-I08 批量导入②：按预览 token 入库（status=已上架，记汇总日志） */
    @PostMapping("/import/confirm")
    @RequirePermission("interviewbank:edit")
    public ApiResponse<InterviewImportConfirmResponse> importConfirm(
            @RequestBody ImportConfirmBody body) {
        return ApiResponse.ok(interviewQuestionImportService.confirm(body.previewToken()));
    }

    /** A-I15 下载导入模板（6 列表头 + 1 行示例） */
    @GetMapping("/import/template")
    @RequirePermission("interviewbank:edit")
    public ResponseEntity<byte[]> importTemplate() {
        byte[] body = interviewQuestionImportService.buildTemplate();
        String filename = "interview_question_import_template.xlsx";
        String encoded = URLEncoder.encode(filename, StandardCharsets.UTF_8)
                .replace("+", "%20");
        return ResponseEntity.ok()
                .contentType(new MediaType("application", "vnd.openxmlformats-officedocument.spreadsheetml.sheet"))
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename*=UTF-8''" + encoded)
                .body(body);
    }

    /** 导入确认入参（token 从请求体携带，不入 URL，api-rules §2.5） */
    record ImportConfirmBody(String previewToken) {
    }
}
