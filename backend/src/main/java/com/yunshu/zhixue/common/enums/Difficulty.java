package com.yunshu.zhixue.common.enums;

import lombok.Getter;

/**
 * 难度（题目 / 面试题 / 面试记录共用，03 §5 枚举）。
 */
@Getter
public enum Difficulty {

    EASY(1, "简单"),
    MEDIUM(2, "中等"),
    HARD(3, "困难");

    private final int code;
    private final String label;

    Difficulty(int code, String label) {
        this.code = code;
        this.label = label;
    }

    public static Difficulty of(int code) {
        for (Difficulty difficulty : values()) {
            if (difficulty.code == code) {
                return difficulty;
            }
        }
        throw new IllegalArgumentException("未知难度: " + code);
    }
}