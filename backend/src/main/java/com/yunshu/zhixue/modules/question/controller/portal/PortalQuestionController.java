package com.yunshu.zhixue.modules.question.controller.portal;

import com.yunshu.zhixue.common.exception.BizException;
import com.yunshu.zhixue.common.exception.ErrorCode;
import com.yunshu.zhixue.common.response.ApiResponse;
import com.yunshu.zhixue.common.response.PageResult;
import com.yunshu.zhixue.modules.question.dto.PortalQuestionDetail;
import com.yunshu.zhixue.modules.question.dto.PortalQuestionListItem;
import com.yunshu.zhixue.modules.question.service.QuestionService;
import com.yunshu.zhixue.security.CurrentUser;
import com.yunshu.zhixue.security.LoginUser;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 学员端题库浏览-题目（04 §4.3 P-B03/P-B04，公开，PORTAL_PERMIT_ALL 放行）。
 *
 * <p>P-B04 为**可选认证**：未携带令牌 → 匿名视图（仅题干 + 选项）；
 * 携带令牌但无法建立认证（过期/拉黑/无效）→ 401（10001，交由前端静默续期后重试）；
 * 认证成功 → 追加 answer / analysis / inWrongBook。
 */
@RestController
@RequestMapping("/api/portal/v1/questions")
@RequiredArgsConstructor
public class PortalQuestionController {

    private final QuestionService questionService;

    /** P-B03 题目列表（公开浏览）：四类筛选 + 关键词 + 分页，不含选项与答案 */
    @GetMapping
    public ApiResponse<PageResult<PortalQuestionListItem>> list(
            @RequestParam(required = false) Long subjectId,
            @RequestParam(required = false) Long stageId,
            @RequestParam(required = false) Integer type,
            @RequestParam(required = false) Integer difficulty,
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) Long page,
            @RequestParam(required = false) Long pageSize) {
        return ApiResponse.ok(questionService.portalList(
                subjectId, stageId, type, difficulty, keyword, page, pageSize));
    }

    /** P-B04 题目详情（可选认证） */
    @GetMapping("/{id}")
    public ApiResponse<PortalQuestionDetail> detail(@PathVariable Long id,
                                                    HttpServletRequest request) {
        return ApiResponse.ok(questionService.portalDetail(id, resolveStudentId(request)));
    }

    /** 匿名 → null；带令牌但未建立认证 → 401（04 P-B04 错误码口径） */
    private Long resolveStudentId(HttpServletRequest request) {
        String header = request.getHeader(HttpHeaders.AUTHORIZATION);
        if (header == null || !header.startsWith("Bearer ")) {
            return null;
        }
        return CurrentUser.find()
                .map(LoginUser::getId)
                .orElseThrow(() -> BizException.of(ErrorCode.UNAUTHORIZED));
    }
}
