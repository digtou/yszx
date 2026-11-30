package com.yunshu.zhixue.common.enums;

import lombok.Getter;

/**
 * 题目类型（03 §5 枚举，DB 存储值即 API 取值，04 附录 C）。
 */
@Getter
public enum QuestionType {

    SINGLE(1, "单选"),
    MULTIPLE(2, "多选"),
    JUDGE(3, "判断"),
    SHORT(4, "简答");

    private final int code;
    private final String label;

    QuestionType(int code, String label) {
        this.code = code;
        this.label = label;
    }

    /** 是否为有选项的题型（单选/多选），判断与简答无选项行 */
    public boolean hasOptions() {
        return this == SINGLE || this == MULTIPLE;
    }

    public static QuestionType of(int code) {
        for (QuestionType type : values()) {
            if (type.code == code) {
                return type;
            }
        }
        throw new IllegalArgumentException("未知题目类型: " + code);
    }
}