package com.yunshu.zhixue.modules.question.dto;

/**
 * 批量上下架结果（04 A-Q10）：仅对可流转行执行，跳过行不报错。
 */
public record BatchStatusResponse(int updatedCount, int skippedCount) {
}
