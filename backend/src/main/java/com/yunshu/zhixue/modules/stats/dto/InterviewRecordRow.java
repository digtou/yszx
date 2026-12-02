package com.yunshu.zhixue.modules.stats.dto;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 学员 AI 面试记录行（04 A-U07，字段口径同 P-I01 面试记录列表）。
 *
 * <p>`completedAt` 为完成时间（出参已转 Asia/Shanghai 展示值，04 §2.11）；
 * `difficulty` 难度枚举直传（1 简单 / 2 中等 / 3 困难，前端映射文案）；
 * `overallScore` 为 DECIMAL(3,1)、满分 10.0，可为空（null，前端显示「-」）。
 */
public record InterviewRecordRow(
        Long id,
        LocalDateTime completedAt,
        String subjectName,
        Integer difficulty,
        Integer questionCount,
        BigDecimal overallScore
) {
}
