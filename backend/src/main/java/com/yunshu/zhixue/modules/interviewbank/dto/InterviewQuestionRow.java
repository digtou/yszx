package com.yunshu.zhixue.modules.interviewbank.dto;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 面试题列表行（04 A-I01）：题干/主题/难度/标签/所属学科/来源。
 *
 * <p>`tags` 按 04 §2 多值字段口径返回字符串数组（服务端按半角逗号拆分、去空）。
 *
 * @param difficulty 1 简单 / 2 中等 / 3 困难
 * @param sourceType 1 知识库文档解析（历史值）/ 2 手工录入 / 3 手动导入（Excel）
 */
public record InterviewQuestionRow(
        Long id,
        String content,
        String topic,
        Integer difficulty,
        List<String> tags,
        Long subjectId,
        String subjectName,
        Integer sourceType,
        String sourceDocName,
        Integer sourceSeq,
        LocalDateTime createdAt
) {
}
