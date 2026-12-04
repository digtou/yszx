package com.yunshu.zhixue.modules.stats.controller.admin;

import com.yunshu.zhixue.common.response.ApiResponse;
import com.yunshu.zhixue.common.response.PageResult;
import com.yunshu.zhixue.modules.stats.dto.ActivityRow;
import com.yunshu.zhixue.modules.stats.dto.AdminOverviewResponse;
import com.yunshu.zhixue.modules.stats.dto.QuestionDistributionResponse;
import com.yunshu.zhixue.modules.stats.dto.UserGrowthResponse;
import com.yunshu.zhixue.modules.stats.service.DashboardService;
import com.yunshu.zhixue.security.RequirePermission;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 管理端数据看板接口（04 §5.2 A-D01~A-D04，权限 dashboard:view）。
 *
 * <p>指标与趋势读 5 分钟热点缓存（D22），最近活动强实时不缓存。
 */
@RestController
@RequestMapping("/api/admin/v1/dashboard")
@RequiredArgsConstructor
public class AdminDashboardController {

    private final DashboardService dashboardService;

    /** A-D01 统计卡 4：学科数/题目数/注册用户/AI 面试次数 + 近 7 天趋势 */
    @GetMapping("/overview")
    @RequirePermission("dashboard:view")
    public ApiResponse<AdminOverviewResponse> overview() {
        return ApiResponse.ok(dashboardService.overview());
    }

    /** A-D02 用户增长曲线（日粒度；range 仅 7/30/90，非法值 10000） */
    @GetMapping("/user-growth")
    @RequirePermission("dashboard:view")
    public ApiResponse<UserGrowthResponse> userGrowth(
            @RequestParam(defaultValue = "7") int range) {
        return ApiResponse.ok(dashboardService.userGrowth(range));
    }

    /** A-D03 题目学科分布（不分页白名单，04 §3.2） */
    @GetMapping("/question-distribution")
    @RequirePermission("dashboard:view")
    public ApiResponse<QuestionDistributionResponse> questionDistribution() {
        return ApiResponse.ok(dashboardService.questionDistribution());
    }

    /** A-D04 最近活动（operation_log 最新在前，不缓存） */
    @GetMapping("/recent-activities")
    @RequirePermission("dashboard:view")
    public ApiResponse<PageResult<ActivityRow>> recentActivities(
            @RequestParam(required = false) Long page,
            @RequestParam(required = false) Long pageSize) {
        return ApiResponse.ok(dashboardService.recentActivities(page, pageSize));
    }
}
