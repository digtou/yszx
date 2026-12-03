package com.yunshu.zhixue.modules.ai.dto;

import java.util.List;

/**
 * 简答批改结果（04 §4.4 P-P02）：0~10 整数分 + 评语 + 关键要点。
 *
 * @param degraded true = 大模型未配置或调用失败，已降级为关键词规则判分（前端提示仅供参考）
 */
public record GradeResult(
        int score,
        String feedback,
        List<String> keyPoints,
        boolean degraded
) {
}
