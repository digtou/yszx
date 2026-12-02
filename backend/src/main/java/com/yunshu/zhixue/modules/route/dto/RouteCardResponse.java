package com.yunshu.zhixue.modules.route.dto;

import java.util.List;

/**
 * 学习路线卡片（04 A-R01，全量返回、按 id 倒序）。
 *
 * <p>`icon` 为空时前端用 `subjectIcon`（学科图标）兜底——为兑现该兜底口径随卡片附带学科图标。
 * `coursePreview` 取学习顺序前 4 门（原型卡片「课程预览」）。
 *
 * @param status     1 启用 / 0 禁用
 * @param statusLabel 状态文案（已启用/已禁用）
 */
public record RouteCardResponse(
        Long id,
        String name,
        String icon,
        Long subjectId,
        String subjectName,
        String subjectIcon,
        String targetEducation,
        String description,
        Integer status,
        String statusLabel,
        long courseCount,
        long totalDurationMinutes,
        List<CoursePreviewItem> coursePreview
) {

    /** 课程预览项 */
    public record CoursePreviewItem(Long courseId, String name, String bvid, Integer durationMinutes) {
    }
}
