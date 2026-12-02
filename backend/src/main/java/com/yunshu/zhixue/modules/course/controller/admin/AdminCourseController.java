package com.yunshu.zhixue.modules.course.controller.admin;

import com.yunshu.zhixue.common.response.ApiResponse;
import com.yunshu.zhixue.common.response.PageResult;
import com.yunshu.zhixue.modules.course.dto.CourseImportConfirmRequest;
import com.yunshu.zhixue.modules.course.dto.CourseImportConfirmResponse;
import com.yunshu.zhixue.modules.course.dto.CourseImportPreviewResponse;
import com.yunshu.zhixue.modules.course.dto.CourseRow;
import com.yunshu.zhixue.modules.course.dto.CourseSaveRequest;
import com.yunshu.zhixue.modules.course.dto.CourseStatsResponse;
import com.yunshu.zhixue.modules.course.service.CourseImportService;
import com.yunshu.zhixue.modules.course.service.CourseService;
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
 * B 站课程库接口（04 §5.4 A-C01~A-C08）。
 *
 * <p>权限点 course:view/add/edit/delete；导入 A-C06~A-C08 统一校验 course:add（阶段 8 确认，
 * 覆盖更新已有课程不额外要求 course:edit）。课程库无上架/下架接口（03 course 表无 status）。
 */
@RestController
@RequestMapping("/api/admin/v1/courses")
@RequiredArgsConstructor
public class AdminCourseController {

    private final CourseService courseService;
    private final CourseImportService courseImportService;

    /** A-C01 统计卡（附带 subjects 学科字典） */
    @GetMapping("/stats")
    @RequirePermission("course:view")
    public ApiResponse<CourseStatsResponse> stats() {
        return ApiResponse.ok(courseService.stats());
    }

    /** A-C02 课程列表（分页） */
    @GetMapping
    @RequirePermission("course:view")
    public ApiResponse<PageResult<CourseRow>> list(
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) Long subjectId,
            @RequestParam(required = false) Integer source,
            @RequestParam(required = false) Long page,
            @RequestParam(required = false) Long pageSize) {
        return ApiResponse.ok(courseService.list(keyword, subjectId, source, page, pageSize));
    }

    /** A-C03 新增课程（subjectIds 有序数组：第一个为主学科，[]=「其他学科」） */
    @PostMapping
    @RequirePermission("course:add")
    @OperationLog(value = "新增", targetType = "课程", targetName = "#request.name()")
    public ApiResponse<Void> create(@Valid @RequestBody CourseSaveRequest request) {
        courseService.create(request);
        return ApiResponse.ok();
    }

    /** A-C04 编辑课程（subjectIds 缺省/null=不修改，[]=清空） */
    @PutMapping("/{id}")
    @RequirePermission("course:edit")
    @OperationLog(value = "修改", targetType = "课程", targetName = "#request.name()")
    public ApiResponse<Void> update(@PathVariable Long id,
                                    @Valid @RequestBody CourseSaveRequest request) {
        courseService.update(id, request);
        return ApiResponse.ok();
    }

    /** A-C05 删除课程（被路线引用 → 30007） */
    @DeleteMapping("/{id}")
    @RequirePermission("course:delete")
    @OperationLog(value = "删除", targetType = "课程", targetName = "#id")
    public ApiResponse<Void> delete(@PathVariable Long id) {
        courseService.delete(id);
        return ApiResponse.ok();
    }

    /** A-C06 批量导入①：上传 Excel 预览（任一行无效 → 30005 整份拒绝） */
    @PostMapping("/import/preview")
    @RequirePermission("course:add")
    public ApiResponse<CourseImportPreviewResponse> importPreview(
            @RequestParam("file") MultipartFile file) {
        return ApiResponse.ok(courseImportService.preview(file));
    }

    /** A-C07 批量导入②：按预览 token 入库（记 1 条汇总操作日志） */
    @PostMapping("/import/confirm")
    @RequirePermission("course:add")
    public ApiResponse<CourseImportConfirmResponse> importConfirm(
            @Valid @RequestBody CourseImportConfirmRequest request) {
        return ApiResponse.ok(courseImportService.confirm(request.previewToken()));
    }

    /** A-C08 下载导入模板（.xlsx，文件名按 RFC 5987 编码） */
    @GetMapping("/import/template")
    @RequirePermission("course:add")
    public ResponseEntity<byte[]> importTemplate() {
        byte[] body = courseImportService.buildTemplate();
        String filename = "course_import_template.xlsx";
        String encoded = URLEncoder.encode(filename, StandardCharsets.UTF_8)
                .replace("+", "%20");
        return ResponseEntity.ok()
                .contentType(new MediaType("application", "vnd.openxmlformats-officedocument.spreadsheetml.sheet"))
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename*=UTF-8''" + encoded)
                .body(body);
    }
}
