package com.yunshu.zhixue.modules.subject.dto;

/**
 * P-B01 学科列表项（04 §4.3，公开）：题库中心左侧学科栏。
 *
 * @param stageCount 该学科下**启用**阶段数（无阶段显示 0）
 */
public record PortalSubjectItem(
        Long id,
        String name,
        String icon,
        String description,
        long stageCount,
        Integer sortOrder
) {
}
