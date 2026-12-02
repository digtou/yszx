package com.yunshu.zhixue.modules.question.dto;

import java.util.List;

/**
 * 题库统计卡 + 阶段字典（04 A-Q01）。
 *
 * <p>统计宽口径（仅排除逻辑删除）；`stages` 为按学科分组的阶段字典（D4-14）：
 * 仅未删除学科与阶段，学科按 sortOrder 升序、阶段按 sortOrder 升序，无阶段的学科不出现。
 *
 * @param total       题目总数
 * @param published   已上架数（status=1）
 * @param pending     待审核数（status=3）
 * @param singleCount 单选数（type=1）
 * @param multiCount  多选数（type=2）
 * @param judgeCount  判断数（type=3）
 * @param shortCount  简答数（type=4）
 */
public record QuestionStatsResponse(
        long total,
        long published,
        long pending,
        long singleCount,
        long multiCount,
        long judgeCount,
        long shortCount,
        List<StageGroup> stages
) {

    /** 阶段字典分组（按学科） */
    public record StageGroup(Long subjectId, String subjectName, List<StageItem> stages) {
    }

    /** 阶段字典项 */
    public record StageItem(Long id, String name) {
    }
}
