package com.yunshu.zhixue.modules.question.dto;

import java.util.List;

/**
 * 题目导入预览（04 A-Q12，两段式①）。
 *
 * <p>任一行无效 → 30005 整份拒绝（不存在「无效行」状态）；警告行照常写入。
 *
 * @param rows    行明细（最多 200 行）
 * @param warnings 警告明细（最多 200 条）
 * @param previewToken 预览 token（Redis，键含管理员 id，TTL 30min）
 */
public record ImportPreviewResponse(
        String fileName,
        long fileSize,
        int totalCount,
        int warningCount,
        List<Row> rows,
        List<Warning> warnings,
        String previewToken
) {

    /** 预览行 */
    public record Row(
            int row,
            String content,
            String typeLabel,
            String difficultyLabel,
            String stageName,
            String subjectName,
            int optionCount,
            String answerSummary
    ) {
    }

    /** 警告明细 */
    public record Warning(int row, String reason) {
    }
}
