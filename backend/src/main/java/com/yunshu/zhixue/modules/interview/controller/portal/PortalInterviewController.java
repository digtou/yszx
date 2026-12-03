package com.yunshu.zhixue.modules.interview.controller.portal;

import com.yunshu.zhixue.common.response.ApiResponse;
import com.yunshu.zhixue.common.response.PageResult;
import com.yunshu.zhixue.modules.interview.dto.InterviewAdvanceRequest;
import com.yunshu.zhixue.modules.interview.dto.InterviewConfigResponse;
import com.yunshu.zhixue.modules.interview.dto.InterviewFinishResponse;
import com.yunshu.zhixue.modules.interview.dto.InterviewRecordItem;
import com.yunshu.zhixue.modules.interview.dto.InterviewReportResponse;
import com.yunshu.zhixue.modules.interview.dto.InterviewStartRequest;
import com.yunshu.zhixue.modules.interview.dto.InterviewStartResponse;
import com.yunshu.zhixue.modules.interview.dto.InterviewStatsResponse;
import com.yunshu.zhixue.modules.interview.service.InterviewReportService;
import com.yunshu.zhixue.modules.interview.service.InterviewSessionService;
import com.yunshu.zhixue.security.CurrentUser;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

/**
 * 学员端 AI 面试接口（04 §4.7 P-I01~P-I08），均需学员登录。
 *
 * <p>P-I03 为 POST + text/event-stream 流式返回（04 §2.9：fetch + ReadableStream 消费，
 * EventSource 仅支持 GET 不适用）；业务预检失败在流建立前以 JSON 返回。
 * 面试流程（需求 3.8.2 修订）：固定开场白自我介绍（不计题数）→ 按作答上下文逐题
 * 动态抽题 → 每题主问题 0~2 轮追问（不计题数）→ 全部答完 finish 时统一评分。
 */
@RestController
@RequestMapping("/api/portal/v1/interview")
@RequiredArgsConstructor
public class PortalInterviewController {

    private final InterviewSessionService sessionService;
    private final InterviewReportService reportService;

    /** P-I01 面试配置（方向/难度/题量/今日剩余配额/固定超时） */
    @GetMapping("/config")
    public ApiResponse<InterviewConfigResponse> config() {
        return ApiResponse.ok(sessionService.config(CurrentUser.requireId()));
    }

    /** P-I02 发起面试：扣配额 + 出题写 Redis 暂存，返回不含答案的题目 */
    @PostMapping("/sessions")
    public ApiResponse<InterviewStartResponse> start(@Valid @RequestBody InterviewStartRequest request) {
        return ApiResponse.ok(sessionService.start(CurrentUser.requireId(), request));
    }

    /**
     * P-I03 面试推进（SSE，04 §4.7 修订）：提交本轮作答，事件流 status →
     * question（动态抽题）/ followup（追问）/ done（答完）；面试过程中不评分。
     */
    @PostMapping(value = "/sessions/{sessionId}/answers",
            produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public SseEmitter answer(@PathVariable String sessionId,
                             @Valid @RequestBody InterviewAdvanceRequest request) {
        return sessionService.advance(CurrentUser.requireId(), sessionId, request);
    }

    /** P-I04 结束面试（无请求体）：统一评分 + AI 报告，单事务落库返回报告 id */
    @PostMapping("/sessions/{sessionId}/finish")
    public ApiResponse<InterviewFinishResponse> finish(@PathVariable String sessionId) {
        return ApiResponse.ok(sessionService.finish(CurrentUser.requireId(), sessionId));
    }

    /** P-I05 面试报告详情（含逐题回放、趋势、AI 覆盖率） */
    @GetMapping("/reports/{reportId}")
    public ApiResponse<InterviewReportResponse> report(@PathVariable Long reportId) {
        return ApiResponse.ok(reportService.detail(CurrentUser.requireId(), reportId));
    }

    /** P-I06 重新生成报告（基于既有逐题得分重调 AI，覆盖原报告） */
    @PostMapping("/reports/{reportId}/regenerate")
    public ApiResponse<InterviewReportResponse> regenerate(@PathVariable Long reportId) {
        return ApiResponse.ok(reportService.regenerate(CurrentUser.requireId(), reportId));
    }

    /** P-I07 面试记录（完成时间倒序分页） */
    @GetMapping("/records")
    public ApiResponse<PageResult<InterviewRecordItem>> records(
            @RequestParam(required = false) Long page,
            @RequestParam(required = false) Long pageSize) {
        return ApiResponse.ok(reportService.records(CurrentUser.requireId(), page, pageSize));
    }

    /** P-I08 面试统计（总次数/平均分/最高分/累计时长） */
    @GetMapping("/records/stats")
    public ApiResponse<InterviewStatsResponse> stats() {
        return ApiResponse.ok(reportService.stats(CurrentUser.requireId()));
    }
}
