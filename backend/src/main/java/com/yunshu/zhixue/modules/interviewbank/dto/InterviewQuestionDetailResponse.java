package com.yunshu.zhixue.modules.interviewbank.dto;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 面试题详情（04 A-I02）：全字段 + 来源信息。
 *
 * <p>来源三字段只讲出处、不随编辑变化（D4-19）；
 * `sourceType=1` 仅存在于历史数据（知识库文档解析已下线，D4-17）。
 *
 * @param difficulty 1 简单 / 2 中等 / 3 困难
 * @param status     1 已上架 / 2 已下架（本模块无上架/下架入口）
 */
public record InterviewQuestionDetailResponse(
        Long id,
        Long subjectId,
        String subjectName,
        String content,
        String referenceAnswer,
        String topic,
        Integer difficulty,
        List<String> tags,
        Integer sourceType,
        String sourceDocName,
        Integer sourceSeq,
        Integer status,
        LocalDateTime createdAt,
        LocalDateTime updatedAt
) {
}
