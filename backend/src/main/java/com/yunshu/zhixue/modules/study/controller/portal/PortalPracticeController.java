package com.yunshu.zhixue.modules.study.controller.portal;

import com.yunshu.zhixue.common.response.ApiResponse;
import com.yunshu.zhixue.modules.study.dto.PracticeStartRequest;
import com.yunshu.zhixue.modules.study.dto.PracticeStartResponse;
import com.yunshu.zhixue.modules.study.dto.PracticeSubmitRequest;
import com.yunshu.zhixue.modules.study.dto.PracticeSubmitResponse;
import com.yunshu.zhixue.modules.study.service.PracticeService;
import com.yunshu.zhixue.security.CurrentUser;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 学员端刷题练习接口（04 §4.4 P-P01/P-P02），均需学员登录。
 *
 * <p>P-P01 组卷（无服务端状态）· P-P02 判分提交（客观题代码判定 + 简答 AI 批改）。
 * practiceId 为前端生成的会话标识，路径占位不校验（阶段 5 评审 A6）。
 */
@RestController
@RequestMapping("/api/portal/v1/practice")
@RequiredArgsConstructor
public class PortalPracticeController {

    private final PracticeService practiceService;

    /** P-P01 开始练习：按 source 组卷，题目卡不含答案与解析 */
    @PostMapping("/start")
    public ApiResponse<PracticeStartResponse> start(@Valid @RequestBody PracticeStartRequest request) {
        return ApiResponse.ok(practiceService.start(CurrentUser.requireId(), request));
    }

    /** P-P02 提交作答：逐题判分并返回结果（答案/解析/简答 AI 评分卡）；practiceId 仅路径占位不校验（A6） */
    @PostMapping("/{practiceId}/submit")
    public ApiResponse<PracticeSubmitResponse> submit(
            @PathVariable String practiceId,
            @Valid @RequestBody PracticeSubmitRequest request) {
        return ApiResponse.ok(practiceService.submit(CurrentUser.requireId(), request));
    }
}
