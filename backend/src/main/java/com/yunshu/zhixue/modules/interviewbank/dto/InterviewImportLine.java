package com.yunshu.zhixue.modules.interviewbank.dto;

/**
 * 面试题导入行（预览暂存 Redis 的行数据，A-I07 → A-I08）。
 *
 * <p>逐行按文件中的主题/难度/标签入库（D4-16，无批量覆盖）；
 * `seq` 为数据行序号（表头不计、从 1 开始），落 `source_seq`。
 *
 * @param difficulty 已解析的难度值 1~3
 */
public record InterviewImportLine(
        int row,
        int seq,
        Long subjectId,
        String content,
        String referenceAnswer,
        String topic,
        Integer difficulty,
        String tags
) {
}
