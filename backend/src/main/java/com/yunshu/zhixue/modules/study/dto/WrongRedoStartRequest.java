package com.yunshu.zhixue.modules.study.dto;

import jakarta.validation.constraints.NotEmpty;

import java.util.List;

/**
 * P-W03 错题重做入参（04 §4.5）：勾选/点入的错题题目 id（questionId，保持请求顺序）。
 * 复用 P-P01 组卷口径（source=wrong_redo），practiceId 由前端自行持有（A6）。
 */
public record WrongRedoStartRequest(
        @NotEmpty(message = "ids 不能为空")
        List<Long> ids
) {
}
