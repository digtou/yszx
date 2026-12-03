package com.yunshu.zhixue.modules.subject.dto;

/**
 * P-B02 阶段列表项（04 §4.3，公开）：学科下的启用阶段。
 *
 * @param questionCount 该阶段**已上架**题目数
 * @param icon          stage.icon（可空，前端用默认图标兜底）
 */
public record PortalStageItem(
        Long id,
        String name,
        String icon,
        long questionCount,
        Integer sortOrder
) {
}
