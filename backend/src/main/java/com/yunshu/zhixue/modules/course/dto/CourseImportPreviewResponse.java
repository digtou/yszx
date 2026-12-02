package com.yunshu.zhixue.modules.course.dto;

import java.util.List;

/**
 * 课程导入预览（04 A-C06，两段式①）。
 *
 * <p>行状态只有「新增 / 覆盖更新 / 警告」三类（任一行无效即整份拒绝 30005，不存在无效行状态）；
 * 警告行照常写入；被路线引用仅作提示，不改变覆盖行为。
 *
 * @param routeReferenceHint 路线引用提示（如「其中 N 门课程已被 M 条学习路线引用」），无引用时为 null
 * @param rows               行明细（最多 200 行）
 * @param warnings           警告明细（最多 200 条）
 * @param previewToken       预览 token（Redis，键含管理员 id，TTL 30min）
 */
public record CourseImportPreviewResponse(
        String fileName,
        long fileSize,
        int totalCount,
        int createCount,
        int updateCount,
        int warningCount,
        String routeReferenceHint,
        List<Row> rows,
        List<Warning> warnings,
        String previewToken
) {

    /** 预览行 */
    public record Row(
            int row,
            String name,
            String bvid,
            Integer durationMinutes,
            String sourceLabel,
            List<String> subjectNames,
            String action
    ) {
    }

    /** 警告明细 */
    public record Warning(int row, String reason) {
    }
}
