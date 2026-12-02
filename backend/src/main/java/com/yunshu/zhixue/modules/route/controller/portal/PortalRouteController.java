package com.yunshu.zhixue.modules.route.controller.portal;

import com.yunshu.zhixue.common.response.ApiResponse;
import com.yunshu.zhixue.modules.route.dto.PortalRouteDetailResponse;
import com.yunshu.zhixue.modules.route.dto.RouteCompleteRequest;
import com.yunshu.zhixue.modules.route.dto.RouteProgressResponse;
import com.yunshu.zhixue.modules.route.dto.RouteSubjectNodeResponse;
import com.yunshu.zhixue.modules.route.service.PortalRouteService;
import com.yunshu.zhixue.security.CurrentUser;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 学员端学习路线接口（04 §4.6 P-R01~P-R03，D4-24 口径），均需学员登录。
 *
 * <p>P-R01 学科与路线列表 · P-R02 路线详情 · P-R03 标记课程完成（幂等，只能标记不可取消）。
 */
@RestController
@RequestMapping("/api/portal/v1")
@RequiredArgsConstructor
public class PortalRouteController {

    private final PortalRouteService portalRouteService;

    /** P-R01 学科与路线列表：学科节点数组（含启用路线摘要，智能默认 = 最近学习优先） */
    @GetMapping("/routes")
    public ApiResponse<List<RouteSubjectNodeResponse>> routes() {
        return ApiResponse.ok(portalRouteService.list(CurrentUser.requireId()));
    }

    /** P-R02 路线详情：有序课程 + 完成态（已删除或未启用 → 10003） */
    @GetMapping("/routes/{id}")
    public ApiResponse<PortalRouteDetailResponse> detail(@PathVariable Long id) {
        return ApiResponse.ok(portalRouteService.detail(CurrentUser.requireId(), id));
    }

    /** P-R03 标记课程完成：幂等写入，返回该路线最新进度 */
    @PostMapping("/route-courses/{id}/complete")
    public ApiResponse<RouteProgressResponse> complete(@PathVariable Long id,
                                                       @Valid @RequestBody RouteCompleteRequest request) {
        return ApiResponse.ok(
                portalRouteService.complete(CurrentUser.requireId(), id, request));
    }
}
