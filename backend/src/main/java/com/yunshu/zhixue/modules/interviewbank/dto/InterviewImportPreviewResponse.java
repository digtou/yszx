package com.yunshu.zhixue.modules.interviewbank.dto;

import java.util.List;

/**
 * 面试题导入预览（04 A-I07，两段式①）。
 *
 * <p>任一行无效 → 30005 整份拒绝（不存在「跳过无效行」的部分导入）；警告行照常写入。
 * `subjectSummary` 汇总各学科题目数（单文件可跨学科混排），供预览页展示「涉及学科」。
 *
 * @param rows    行明细（最多 200 行，行号为 Excel 物理行号，表头为第 1 行）
 * @param warnings 警告明细（最多 200 条；当前只有「难度留空」一种，D4-21）
 * @param previewToken 预览 token（Redis，键含管理员 id，TTL 30min）
 */
public record InterviewImportPreviewResponse(
        String fileName,
        long fileSize,
        int totalCount,
        List<SubjectSummary> subjectSummary,
        int warningCount,
        List<Warning> warnings,
        List<Row> rows,
        String previewToken
) {

    /** 涉及学科汇总 */
    public record SubjectSummary(Long subjectId, String subjectName, int count) {
    }

    /** 预览行 */
    public record Row(
            int row,
            String subjectName,
            String content,
            String topic,
            Integer difficulty,
            String tags
    ) {
    }

    /** 警告明细 */
    public record Warning(int row, String reason) {
    }
}
