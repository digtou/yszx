package com.yunshu.zhixue.modules.question.dto;

import java.util.List;

/**
 * P-B04 题目详情（04 §4.3）：公开可访问；**未登录仅题干 + 选项**，
 * 登录后额外返回 answer（组装展示值：单选=正确项标识/多选=标识集合/判断·简答=原文）、
 * analysis 与 inWrongBook（是否已进入本人错题本）。
 * 选项不含正误标记——正误经 answer 由前端映射（匿名拿不到 answer 即无从判定）。
 */
public record PortalQuestionDetail(
        Long id,
        Integer type,
        Integer difficulty,
        String content,
        String subjectName,
        String stageName,
        List<String> tags,
        List<OptionItem> options,
        String answer,
        String analysis,
        Boolean inWrongBook
) {

    /** 选项（仅 key + text） */
    public record OptionItem(String key, String text) {
    }
}
