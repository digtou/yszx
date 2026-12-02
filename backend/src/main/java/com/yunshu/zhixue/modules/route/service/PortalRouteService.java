package com.yunshu.zhixue.modules.route.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.yunshu.zhixue.common.exception.BizException;
import com.yunshu.zhixue.common.exception.ErrorCode;
import com.yunshu.zhixue.common.util.TimeUtil;
import com.yunshu.zhixue.modules.course.dto.CourseBrief;
import com.yunshu.zhixue.modules.course.service.CourseService;
import com.yunshu.zhixue.modules.route.dto.PortalRouteDetailResponse;
import com.yunshu.zhixue.modules.route.dto.RouteCompleteRequest;
import com.yunshu.zhixue.modules.route.dto.RouteProgressResponse;
import com.yunshu.zhixue.modules.route.dto.RouteSubjectNodeResponse;
import com.yunshu.zhixue.modules.route.entity.LearningRoute;
import com.yunshu.zhixue.modules.route.entity.RouteCourse;
import com.yunshu.zhixue.modules.route.entity.RouteCourseCompletion;
import com.yunshu.zhixue.modules.route.mapper.RouteCourseCompletionMapper;
import com.yunshu.zhixue.modules.route.mapper.RouteCourseMapper;
import com.yunshu.zhixue.modules.route.mapper.RouteMapper;
import com.yunshu.zhixue.modules.subject.dto.SubjectDictItem;
import com.yunshu.zhixue.modules.subject.service.SubjectService;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * 学员端学习路线服务（04 §4.6 P-R01~P-R03，D4-24 口径）。
 *
 * <p>学科 → 路线 → 课程三级展示：学科节点含启用路线摘要（智能默认 = 最近学习优先），
 * 路线详情按 sort_order 返回有序课程并标记完成态，标记完成幂等写 route_course_completion。
 * 跨模块取数只经 SubjectService/CourseService 与 DTO（02 §3.2）；
 * 完成记录批量 join 生效 route_course 一次取回（R7：避免 N+1，孤儿记录天然排除）。
 */
@Service
@RequiredArgsConstructor
public class PortalRouteService {

    private final RouteMapper routeMapper;
    private final RouteCourseMapper routeCourseMapper;
    private final RouteCourseCompletionMapper completionMapper;
    private final SubjectService subjectService;
    private final CourseService courseService;

    /** P-R01 学科与路线列表：全量返回，学科按 sortOrder 升序（字典序），路线按最近学习优先 */
    public List<RouteSubjectNodeResponse> list(Long studentId) {
        List<SubjectDictItem> subjects = subjectService.listDict();
        if (subjects.isEmpty()) {
            return List.of();
        }
        // 启用路线一次取回（status=1 且未删除由逻辑删除插件 + 条件保证），按 id 升序兜底
        List<LearningRoute> enabledRoutes = routeMapper.selectList(Wrappers.<LearningRoute>lambdaQuery()
                .eq(LearningRoute::getStatus, 1)
                .orderByAsc(LearningRoute::getId));
        if (enabledRoutes.isEmpty()) {
            // 无任何启用路线：全部学科以 routeCount=0 返回（R2② 弱化展示）
            return subjects.stream()
                    .map(s -> new RouteSubjectNodeResponse(s.id(), s.name(), s.icon(),
                            0, 0, 0, 0, List.of()))
                    .toList();
        }

        List<Long> routeIds = enabledRoutes.stream().map(LearningRoute::getId).toList();
        Map<Long, List<RouteCourse>> linksByRoute = groupLinks(routeIds);
        Map<Long, List<RouteCourseCompletionMapper.CompletionRow>> completionsByRoute =
                groupCompletions(studentId, routeIds);
        Map<Long, CourseBrief> briefs = briefMap(linksByRoute);

        // 按学科分组启用路线（保持 id 升序）
        Map<Long, List<LearningRoute>> routesBySubject = new LinkedHashMap<>();
        for (LearningRoute route : enabledRoutes) {
            routesBySubject.computeIfAbsent(route.getSubjectId(), k -> new ArrayList<>()).add(route);
        }

        List<RouteSubjectNodeResponse> nodes = new ArrayList<>(subjects.size());
        for (SubjectDictItem subject : subjects) {
            List<LearningRoute> subjectRoutes =
                    routesBySubject.getOrDefault(subject.id(), List.of());
            List<RouteSubjectNodeResponse.RouteBrief> routeBriefs = new ArrayList<>(subjectRoutes.size());
            for (LearningRoute route : subjectRoutes) {
                routeBriefs.add(toRouteBrief(route,
                        linksByRoute.getOrDefault(route.getId(), List.of()),
                        completionsByRoute.getOrDefault(route.getId(), List.of()),
                        briefs));
            }
            // 路线排序：lastCompletedAt 倒序（null 视为最早排最后）→ id 升序（R2③）
            routeBriefs.sort(Comparator
                    .comparing(RouteSubjectNodeResponse.RouteBrief::lastCompletedAt,
                            Comparator.nullsLast(Comparator.reverseOrder()))
                    .thenComparing(RouteSubjectNodeResponse.RouteBrief::id));

            // 学科级统计：全部启用路线课程去重合并（同一课程跨路线只计一次，R2④）
            Set<Long> subjectCourseIds = new HashSet<>();
            Set<Long> subjectCompletedCourseIds = new HashSet<>();
            for (LearningRoute route : subjectRoutes) {
                for (RouteCourse link : linksByRoute.getOrDefault(route.getId(), List.of())) {
                    if (!briefs.containsKey(link.getCourseId())) {
                        continue;
                    }
                    subjectCourseIds.add(link.getCourseId());
                }
                for (RouteCourseCompletionMapper.CompletionRow row
                        : completionsByRoute.getOrDefault(route.getId(), List.of())) {
                    if (briefs.containsKey(row.courseId())) {
                        subjectCompletedCourseIds.add(row.courseId());
                    }
                }
            }
            subjectCompletedCourseIds.retainAll(subjectCourseIds);
            nodes.add(new RouteSubjectNodeResponse(
                    subject.id(), subject.name(), subject.icon(),
                    routeBriefs.size(),
                    subjectCourseIds.size(),
                    subjectCompletedCourseIds.size(),
                    percent(subjectCompletedCourseIds.size(), subjectCourseIds.size()),
                    routeBriefs));
        }
        return nodes;
    }

    /** P-R02 路线详情：按 id 精确定位，已删除或未启用按不存在处理（10003） */
    public PortalRouteDetailResponse detail(Long studentId, Long id) {
        LearningRoute route = requireEnabledRoute(id);
        List<RouteCourse> links = routeCourseMapper.selectActiveByRouteId(id);
        Map<Long, CourseBrief> briefs = briefMap(
                Map.of(id, links));
        Set<Long> completedRouteCourseIds = completedRouteCourseIds(studentId, id);

        List<PortalRouteDetailResponse.CourseItem> courses = new ArrayList<>(links.size());
        for (RouteCourse link : links) {
            CourseBrief brief = briefs.get(link.getCourseId());
            if (brief == null) {
                continue;
            }
            courses.add(new PortalRouteDetailResponse.CourseItem(
                    link.getId(), brief.id(), brief.name(), brief.bvid(), brief.durationMinutes(),
                    brief.source(), brief.coverUrl(),
                    completedRouteCourseIds.contains(link.getId()),
                    link.getSortOrder()));
        }
        return new PortalRouteDetailResponse(
                route.getId(), route.getName(), route.getSubjectId(),
                route.getTargetEducation(), route.getDescription(), courses);
    }

    /** P-R03 标记课程完成：幂等写入（重复标记不改 completed_at），返回路线最新进度 */
    @Transactional
    public RouteProgressResponse complete(Long studentId, Long routeCourseId, RouteCompleteRequest request) {
        RouteCourse link = routeCourseMapper.selectById(routeCourseId);
        if (link == null) {
            // 10003：路线课程不存在或已删除
            throw BizException.of(ErrorCode.NOT_FOUND, "路线课程不存在或已被删除");
        }
        if (!Objects.equals(link.getCourseId(), request.courseId())) {
            // 10004：courseId 不属于该路线
            throw BizException.of(ErrorCode.CONFLICT, "该课程不在此路线中");
        }
        LearningRoute route = routeMapper.selectById(link.getRouteId());
        if (route == null) {
            throw BizException.of(ErrorCode.NOT_FOUND, "学习路线不存在或已被删除");
        }
        if (route.getStatus() == null || route.getStatus() != 1) {
            // 10004：路线未启用
            throw BizException.of(ErrorCode.CONFLICT, "该学习路线未启用");
        }

        Long exists = completionMapper.selectCount(Wrappers.<RouteCourseCompletion>lambdaQuery()
                .eq(RouteCourseCompletion::getStudentId, studentId)
                .eq(RouteCourseCompletion::getRouteCourseId, routeCourseId));
        if (exists == null || exists == 0) {
            RouteCourseCompletion row = new RouteCourseCompletion();
            row.setStudentId(studentId);
            row.setRouteCourseId(routeCourseId);
            row.setCompletedAt(LocalDateTime.now(ZoneOffset.UTC));
            try {
                completionMapper.insert(row);
            } catch (DataIntegrityViolationException e) {
                // 并发重复标记：唯一键兜底，按幂等成功处理（不改已有 completed_at）
            }
        }
        return routeProgress(studentId, route.getId());
    }

    // ---------- 内部工具 ----------

    /** 路线进度（P-R01 路线级统计与 P-R03 重算共用口径） */
    private RouteProgressResponse routeProgress(Long studentId, Long routeId) {
        List<RouteCourse> links = routeCourseMapper.selectActiveByRouteId(routeId);
        Set<Long> completedIds = completedRouteCourseIds(studentId, routeId);
        long courseCount = links.size();
        long completed = links.stream().filter(l -> completedIds.contains(l.getId())).count();
        return new RouteProgressResponse(courseCount, completed, percent(completed, courseCount));
    }

    private RouteSubjectNodeResponse.RouteBrief toRouteBrief(
            LearningRoute route,
            List<RouteCourse> links,
            List<RouteCourseCompletionMapper.CompletionRow> completions,
            Map<Long, CourseBrief> briefs) {
        Set<Long> completedIds = new HashSet<>();
        LocalDateTime lastCompletedAt = null;
        for (RouteCourseCompletionMapper.CompletionRow row : completions) {
            completedIds.add(row.routeCourseId());
            if (row.completedAt() != null
                    && (lastCompletedAt == null || row.completedAt().isAfter(lastCompletedAt))) {
                lastCompletedAt = row.completedAt();
            }
        }
        long courseCount = 0;
        long completed = 0;
        for (RouteCourse link : links) {
            if (!briefs.containsKey(link.getCourseId())) {
                continue;
            }
            courseCount++;
            if (completedIds.contains(link.getId())) {
                completed++;
            }
        }
        return new RouteSubjectNodeResponse.RouteBrief(
                route.getId(), route.getName(), route.getTargetEducation(), route.getDescription(),
                courseCount, completed, percent(completed, courseCount),
                TimeUtil.toDisplay(lastCompletedAt));
    }

    /** 生效路线（未删除且启用），否则 10003 */
    private LearningRoute requireEnabledRoute(Long id) {
        LearningRoute route = routeMapper.selectById(id);
        if (route == null || route.getStatus() == null || route.getStatus() != 1) {
            throw BizException.of(ErrorCode.NOT_FOUND, "学习路线不存在、已删除或未启用");
        }
        return route;
    }

    private Map<Long, List<RouteCourse>> groupLinks(List<Long> routeIds) {
        Map<Long, List<RouteCourse>> map = new HashMap<>();
        for (RouteCourse link : routeCourseMapper.selectActiveByRouteIds(routeIds)) {
            map.computeIfAbsent(link.getRouteId(), k -> new ArrayList<>()).add(link);
        }
        return map;
    }

    private Map<Long, List<RouteCourseCompletionMapper.CompletionRow>> groupCompletions(
            Long studentId, List<Long> routeIds) {
        Map<Long, List<RouteCourseCompletionMapper.CompletionRow>> map = new HashMap<>();
        for (RouteCourseCompletionMapper.CompletionRow row
                : completionMapper.selectCompletionsByStudentAndRouteIds(studentId, routeIds)) {
            map.computeIfAbsent(row.routeId(), k -> new ArrayList<>()).add(row);
        }
        return map;
    }

    /** 学员在指定路线下已完成的 route_course.id 集合（join 生效关联行，孤儿记录排除） */
    private Set<Long> completedRouteCourseIds(Long studentId, Long routeId) {
        Set<Long> set = new HashSet<>();
        for (RouteCourseCompletionMapper.CompletionRow row
                : completionMapper.selectCompletionsByStudentAndRouteIds(studentId, List.of(routeId))) {
            set.add(row.routeCourseId());
        }
        return set;
    }

    /** 各路线课程简要信息（一次批量取回，避免 N+1） */
    private Map<Long, CourseBrief> briefMap(Map<Long, List<RouteCourse>> linksByRoute) {
        Set<Long> courseIds = new HashSet<>();
        for (List<RouteCourse> links : linksByRoute.values()) {
            for (RouteCourse link : links) {
                courseIds.add(link.getCourseId());
            }
        }
        Map<Long, CourseBrief> map = new HashMap<>();
        if (courseIds.isEmpty()) {
            return map;
        }
        for (CourseBrief brief : courseService.listBriefByIds(courseIds)) {
            map.put(brief.id(), brief);
        }
        return map;
    }

    /** 0~100 整数百分比（四舍五入；分母 0 时为 0） */
    private static int percent(long completed, long total) {
        if (total <= 0) {
            return 0;
        }
        return (int) Math.round(completed * 100.0 / total);
    }
}
