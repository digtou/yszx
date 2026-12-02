package com.yunshu.zhixue.modules.subject.dto;

import java.util.List;

/**
 * 学科卡片（04 A-S02，全量不分页）：含统计与阶段列表。
 * 管理端返回全部未删除阶段（禁用的也返回，便于重新启用），每项带题目数。
 *
 * @param stages 阶段列表（sortOrder 升序；status 1 启用 / 0 禁用）
 */
public record SubjectCardResponse(
        Long id,
        String name,
        String icon,
        String description,
        String themeColor,
        Integer sortOrder,
        long courseCount,
        long routeCount,
        long questionCount,
        List<StageItem> stages
) {

    /** 阶段列表项 */
    public record StageItem(
            Long id,
            String name,
            String icon,
            Integer sortOrder,
            Integer status,
            long questionCount
    ) {
    }
}
