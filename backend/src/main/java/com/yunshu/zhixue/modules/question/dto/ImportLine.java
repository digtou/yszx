package com.yunshu.zhixue.modules.question.dto;

import java.util.List;

/**
 * 题目导入行（校验通过后的归一化结果，预览暂存 Redis，确认时按行落库）。
 *
 * @param row      Excel 物理行号（表头第 1 行，数据自第 2 行起）
 * @param type     1 单选 / 2 多选 / 3 判断 / 4 简答
 * @param answer   判断 =「正确/错误」；简答 = 参考答案原文（可空）；单选/多选 = null
 * @param options  选项（单选/多选按顺序落 A~F；判断/简答为空）
 */
public record ImportLine(
        int row,
        Long stageId,
        Integer type,
        Integer difficulty,
        String content,
        List<OptionItem> options,
        String answer,
        String analysis,
        String tags
) {

    /** 选项项（correct 标记正确项） */
    public record OptionItem(String text, boolean correct) {
    }
}
