package com.yunshu.zhixue.modules.stats.dto;

import java.util.List;

/**
 * 题目学科分布（04 §5.2 A-D03，不分页白名单）。
 *
 * <p>宽口径：全部未删除题目按所属学科计数（与统计卡「题目数量」同口径）。
 * 学科已删或缺失时 subjectId/subjectName 为 null，前端展示为「其他」。
 */
public record QuestionDistributionResponse(
        List<Item> items
) {

    /** 单学科计数行 */
    public record Item(Long subjectId, String subjectName, long count) {
    }
}
