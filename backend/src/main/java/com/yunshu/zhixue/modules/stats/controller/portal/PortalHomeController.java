package com.yunshu.zhixue.modules.stats.controller.portal;

import com.yunshu.zhixue.common.response.ApiResponse;
import com.yunshu.zhixue.modules.stats.dto.HotStageItem;
import com.yunshu.zhixue.modules.stats.dto.LearningOverviewResponse;
import com.yunshu.zhixue.modules.stats.dto.PlatformStatsResponse;
import com.yunshu.zhixue.modules.stats.service.HomeStatsService;
import com.yunshu.zhixue.security.CurrentUser;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 学员端首页接口（04 §4.2 P-H01~P-H03）。
 *
 * <p>P-H01/P-H02 公开（SecurityConstants.PORTAL_PERMIT_ALL 放行）；
 * P-H03 需登录——学员端 JWT 经 StudentAccountLoader 装载后取当前学员 id。
 */
@RestController
@RequestMapping("/api/portal/v1/home")
@RequiredArgsConstructor
public class PortalHomeController {

    private final HomeStatsService homeStatsService;

    /** P-H01 平台数据（公开）：注册学员/面试题/面试次数/好评率 */
    @GetMapping("/platform-stats")
    public ApiResponse<PlatformStatsResponse> platformStats() {
        return ApiResponse.ok(homeStatsService.platformStats());
    }

    /** P-H02 热门阶段（公开）：按已上架题目数倒序 */
    @GetMapping("/hot-stages")
    public ApiResponse<List<HotStageItem>> hotStages() {
        return ApiResponse.ok(homeStatsService.hotStages());
    }

    /** P-H03 学习概览（登录）：连续天数/正确率/总练习 + 近 7 天趋势 + 今日 + 引导标记 */
    @GetMapping("/learning-overview")
    public ApiResponse<LearningOverviewResponse> learningOverview() {
        return ApiResponse.ok(homeStatsService.learningOverview(CurrentUser.requireId()));
    }
}
