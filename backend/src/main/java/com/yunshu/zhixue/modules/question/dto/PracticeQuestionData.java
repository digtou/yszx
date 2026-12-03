package com.yunshu.zhixue.modules.question.dto;

import java.util.List;

/**
 * 练习用题目全量数据（供 study 模块 P-P01 组卷 / P-P02 判分，02 §3.2 经 Service 取数）。
 *
 * <p>含答案、解析与选项正误（内部判分用），**不得直接序列化给前端**——
 * P-P01 响应由调用方裁剪为仅含题干与选项文本的题目卡。
 *
 * @param stageName  所属阶段名（P-P01 练习标题 / P-B03~B04 面包屑）
 * @param subjectName 所属学科名（P-P01 练习标题 / P-B03~B04 面包屑）
 * @param tags       标签（逗号分隔原文，P-B03~B04 拆数组下发）
 */
public record PracticeQuestionData(
        Long id,
        Long stageId,
        Long subjectId,
        String stageName,
        String subjectName,
        Integer type,
        Integer difficulty,
        String content,
        String answer,
        String analysis,
        String tags,
        List<OptionData> options
) {

    /** 选项（key = A~F；correct 仅供判分，不下发前端） */
    public record OptionData(String key, String text, boolean correct) {
    }
}
