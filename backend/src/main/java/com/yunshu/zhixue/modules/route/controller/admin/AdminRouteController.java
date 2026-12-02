package com.yunshu.zhixue.modules.route.controller.admin;

import com.yunshu.zhixue.common.response.ApiResponse;
import com.yunshu.zhixue.modules.route.dto.RouteAddCoursesResponse;
import com.yunshu.zhixue.modules.route.dto.RouteCandidatesResponse;
import com.yunshu.zhixue.modules.route.dto.RouteCardResponse;
import com.yunshu.zhixue.modules.route.dto.RouteCoursesRequest;
import com.yunshu.zhixue.modules.route.dto.RouteCreateResponse;
import com.yunshu.zhixue.modules.route.dto.RouteDetailResponse;
import com.yunshu.zhixue.modules.route.dto.RouteSaveRequest;
import com.yunshu.zhixue.modules.route.dto.RouteStatusRequest;
import com.yunshu.zhixue.modules.route.service.RouteService;
import com.yunshu.zhixue.security.RequirePermission;
import com.yunshu.zhixue.support.log.OperationLog;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 学习路线管理接口（04 §5.7 A-R01~A-R11）。
 *
 * <p>权限点 route:view/add/edit/delete；课程管理（A-R07~A-R09）随 edit。
 * 路线允许重名（无唯一约束）；A-R01 全量返回（小规模卡片白名单，不分页）。
 */
@RestController
@RequestMapping("/api/admin/v1/routes")
@RequiredArgsConstructor
public class AdminRouteController {

    private final RouteService routeService;

    /** A-R01 路线卡片列表（全量，按 id 倒序） */
    @GetMapping
    @RequirePermission("route:view")
    public ApiResponse<List<RouteCardResponse>> list() {
        return ApiResponse.ok(routeService.list());
    }

    /** A-R10 学科字典（表单下拉，页面只依赖 route:*） */
    @GetMapping("/subject-options")
    @RequirePermission("route:view")
    public ApiResponse<List<RouteService.SubjectOption>> subjectOptions() {
        return ApiResponse.ok(routeService.subjectOptions());
    }

    /** A-R02 新建路线（仅基本信息；返回 id 供弹窗第二步追加课程） */
    @PostMapping
    @RequirePermission("route:add")
    @OperationLog(value = "新增", targetType = "学习路线", targetName = "#request.name()")
    public ApiResponse<RouteCreateResponse> create(@Valid @RequestBody RouteSaveRequest request) {
        return ApiResponse.ok(routeService.create(request));
    }

    /** A-R03 编辑路线基本信息（全量覆盖，status 缺省保持原值） */
    @PutMapping("/{id}")
    @RequirePermission("route:edit")
    @OperationLog(value = "修改", targetType = "学习路线", targetName = "#request.name()")
    public ApiResponse<Void> update(@PathVariable Long id,
                                    @Valid @RequestBody RouteSaveRequest request) {
        routeService.update(id, request);
        return ApiResponse.ok();
    }

    /** A-R04 启用/禁用（仅影响学员端可见性，不校验课程数） */
    @PutMapping("/{id}/status")
    @RequirePermission("route:edit")
    @OperationLog(value = "禁用启用", targetType = "学习路线", targetName = "#id")
    public ApiResponse<Void> updateStatus(@PathVariable Long id,
                                          @Valid @RequestBody RouteStatusRequest request) {
        routeService.updateStatus(id, request.status());
        return ApiResponse.ok();
    }

    /** A-R05 删除路线（逻辑删除 + 级联逻辑删除 route_course） */
    @DeleteMapping("/{id}")
    @RequirePermission("route:delete")
    @OperationLog(value = "删除", targetType = "学习路线", targetName = "#id")
    public ApiResponse<Void> delete(@PathVariable Long id) {
        routeService.delete(id);
        return ApiResponse.ok();
    }

    /** A-R06 路线详情（基本信息 + 课程有序数组） */
    @GetMapping("/{id}/detail")
    @RequirePermission("route:view")
    public ApiResponse<RouteDetailResponse> detail(@PathVariable Long id) {
        return ApiResponse.ok(routeService.detail(id));
    }

    /** A-R07 从课程库批量添加（已在线路中幂等跳过，新课追加末尾） */
    @PostMapping("/{id}/courses")
    @RequirePermission("route:edit")
    @OperationLog(value = "修改", targetType = "学习路线", targetName = "'路线课程 ' + #id")
    public ApiResponse<RouteAddCoursesResponse> addCourses(@PathVariable Long id,
                                                           @Valid @RequestBody RouteCoursesRequest request) {
        return ApiResponse.ok(routeService.addCourses(id, request.courseIds()));
    }

    /** A-R08 从路线移除课程（行翻转 delete_flag，其余 sort_order 不重排） */
    @DeleteMapping("/{id}/courses/{courseId}")
    @RequirePermission("route:edit")
    @OperationLog(value = "修改", targetType = "学习路线", targetName = "'移除路线课程 ' + #courseId")
    public ApiResponse<Void> removeCourse(@PathVariable Long id, @PathVariable Long courseId) {
        routeService.removeCourse(id, courseId);
        return ApiResponse.ok();
    }

    /** A-R09 学习顺序重排（全量有序数组，与库中集合不一致 → 10000） */
    @PutMapping("/{id}/courses/sort")
    @RequirePermission("route:edit")
    @OperationLog(value = "修改", targetType = "学习路线", targetName = "'路线排序 ' + #id")
    public ApiResponse<Void> sortCourses(@PathVariable Long id,
                                         @Valid @RequestBody RouteCoursesRequest request) {
        routeService.sortCourses(id, request.courseIds());
        return ApiResponse.ok();
    }

    /** A-R11 候选课程（「从课程库添加」弹窗数据源，不分页） */
    @GetMapping("/{id}/course-candidates")
    @RequirePermission("route:view")
    public ApiResponse<RouteCandidatesResponse> candidates(@PathVariable Long id,
                                                           @RequestParam(required = false) String keyword) {
        return ApiResponse.ok(routeService.candidates(id, keyword));
    }
}
