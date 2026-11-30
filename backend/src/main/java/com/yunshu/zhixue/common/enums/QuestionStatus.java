package com.yunshu.zhixue.common.enums;

import lombok.Getter;

/**
 * 题目状态（03 §5 枚举、04 附录 C）。
 *
 * <p>状态流转矩阵见 04 附录 D；{@link #DRAFT} 为 DB 预留值，当前不启用。
 */
@Getter
public enum QuestionStatus {

    PUBLISHED(1, "已上架"),
    OFFLINE(2, "已下架"),
    PENDING(3, "待审核"),
    /** 预留值：DB 有枚举，接口不接受该入参、筛选下拉不展示（Q6 定稿） */
    DRAFT(4, "草稿"),
    REJECTED(5, "已驳回");

    private final int code;
    private final String label;

    QuestionStatus(int code, String label) {
        this.code = code;
        this.label = label;
    }

    public static QuestionStatus of(int code) {
        for (QuestionStatus status : values()) {
            if (status.code == code) {
                return status;
            }
        }
        throw new IllegalArgumentException("未知题目状态: " + code);
    }
}