package com.yunshu.zhixue.modules.system.controller;

import com.yunshu.zhixue.common.response.ApiResponse;
import com.yunshu.zhixue.common.response.PageResult;
import com.yunshu.zhixue.modules.system.dto.LogRow;
import com.yunshu.zhixue.modules.system.service.LogService;
import com.yunshu.zhixue.security.RequirePermission;
import com.yunshu.zhixue.support.log.OperationLog;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

/**
 * 操作日志接口（04 §5.11 A-G01~A-G04，权限 system:log_view）。
 *
 * <p>A-G04 清空不加 @OperationLog 注解：清空动作在自身事务内留痕（X7）。
 */
@RestController
@RequestMapping("/api/admin/v1/logs")
@RequiredArgsConstructor
public class AdminLogController {

    private final LogService logService;

    /** A-G01 日志列表（operationType 传 7 组中文标签，见 04 附录 C） */
    @GetMapping
    @RequirePermission("system:log_view")
    public ApiResponse<PageResult<LogRow>> list(
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) String operationType,
            @RequestParam(required = false) String startDate,
            @RequestParam(required = false) String endDate,
            @RequestParam(required = false) Long page,
            @RequestParam(required = false) Long pageSize) {
        return ApiResponse.ok(logService.list(keyword, operationType, startDate, endDate, page, pageSize));
    }

    /** A-G02 日志详情 */
    @GetMapping("/{id}")
    @RequirePermission("system:log_view")
    public ApiResponse<LogRow> detail(@PathVariable Long id) {
        return ApiResponse.ok(logService.detail(id));
    }

    /** A-G03 导出 CSV（带 BOM 直接下载；文件名按 RFC 5987 编码） */
    @GetMapping("/export")
    @RequirePermission("system:log_view")
    @OperationLog(value = "导出", targetType = "操作日志", targetName = "操作日志 CSV")
    public ResponseEntity<byte[]> export(
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) String operationType,
            @RequestParam(required = false) String startDate,
            @RequestParam(required = false) String endDate) {
        String csv = logService.exportCsv(keyword, operationType, startDate, endDate);
        String filename = "操作日志_" + LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMddHHmmss")) + ".csv";
        // RFC 5987 filename*（04 §2.10）：前端优先取 filename*，避免 RFC 2047 乱码
        String encoded = java.net.URLEncoder.encode(filename, StandardCharsets.UTF_8)
                .replace("+", "%20");
        String contentDisposition = "attachment; filename*=UTF-8''" + encoded;
        return ResponseEntity.ok()
                .contentType(new MediaType("text", "csv", StandardCharsets.UTF_8))
                .header(HttpHeaders.CONTENT_DISPOSITION, contentDisposition)
                .body(csv.getBytes(StandardCharsets.UTF_8));
    }

    /** A-G04 清空日志（物理删除；清空动作自身留痕，清空后列表恰余 1 条） */
    @DeleteMapping
    @RequirePermission("system:log_view")
    public ApiResponse<Void> clear() {
        logService.clear();
        return ApiResponse.ok();
    }
}
