package com.yunshu.zhixue.modules.route.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.yunshu.zhixue.common.exception.BizException;
import com.yunshu.zhixue.common.exception.ErrorCode;
import com.yunshu.zhixue.modules.course.dto.CourseBrief;
import com.yunshu.zhixue.modules.course.dto.CourseCandidateItem;
import com.yunshu.zhixue.modules.course.service.CourseService;
import com.yunshu.zhixue.modules.route.dto.RouteAddCoursesResponse;
import com.yunshu.zhixue.modules.route.dto.RouteCandidatesResponse;
import com.yunshu.zhixue.modules.route.dto.RouteCardResponse;
import com.yunshu.zhixue.modules.route.dto.RouteCreateResponse;
import com.yunshu.zhixue.modules.route.dto.RouteDetailResponse;
import com.yunshu.zhixue.modules.route.dto.RouteSaveRequest;
import com.yunshu.zhixue.modules.route.entity.LearningRoute;
import com.yunshu.zhixue.modules.route.entity.RouteCourse;
import com.yunshu.zhixue.modules.route.mapper.RouteCourseMapper;
import com.yunshu.zhixue.modules.route.mapper.RouteMapper;
import com.yunshu.zhixue.modules.subject.dto.SubjectDictItem;
import com.yunshu.zhixue.modules.subject.service.SubjectService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 学习路线服务（04 §5.7 A-R01~A-R11）。
 *
 * <p>路线单学科归属、允许重名；课程经 route_course 引用（顺序即学习顺序，移除留空洞不重排）。
 * 移除为逻辑删除、重新添加复活旧行（唯一键不含 delete_flag）；
 * 删除路线级联逻辑删除 route_course（D4-12⑤），完成记录 route_course_completion 留存不动。
 * 跨模块取数只经 CourseService/SubjectService 与 DTO（02 §3.2）。
 */
@Service
@RequiredArgsConstructor
public class RouteService {

    /** 卡片课程预览条数（原型「课程预览」前 4 门） */
    private static final int PREVIEW_LIMIT = 4;

    private final RouteMapper routeMapper;
    private final RouteCourseMapper routeCourseMapper;
    private final SubjectService subjectService;
    private final CourseService courseService;

    /** 路线卡片列表（A-R01）：全量、按 id 倒序（最新在前），计数按未删除关联课程 */
    public List<RouteCardResponse> list() {
        List<LearningRoute> routes = routeMapper.selectList(Wrappers.<LearningRoute>lambdaQuery()
                .orderByDesc(LearningRoute::getId));
        if (routes.isEmpty()) {
            return List.of();
        }
        Map<Long, SubjectDictItem> subjects = subjectDict();
        List<RouteCourse> links = routeCourseMapper.selectActiveByRouteIds(
                routes.stream().map(LearningRoute::getId).toList());
        Map<Long, CourseBrief> briefs = briefMap(links);

        Map<Long, List<RouteCourse>> linksByRoute = new HashMap<>();
        for (RouteCourse link : links) {
            linksByRoute.computeIfAbsent(link.getRouteId(), k -> new ArrayList<>()).add(link);
        }
        List<RouteCardResponse> cards = new ArrayList<>(routes.size());
        for (LearningRoute route : routes) {
            cards.add(toCard(route, subjects, linksByRoute.getOrDefault(route.getId(), List.of()), briefs));
        }
        return cards;
    }

    /** 路线详情（A-R06）：单卡字段 + 课程扁平有序数组 */
    public RouteDetailResponse detail(Long id) {
        LearningRoute route = requireRoute(id);
        Map<Long, SubjectDictItem> subjects = subjectDict();
        List<RouteCourse> links = routeCourseMapper.selectActiveByRouteId(id);
        Map<Long, CourseBrief> briefs = briefMap(links);

        RouteCardResponse card = toCard(route, subjects, links, briefs);
        List<RouteDetailResponse.CourseItem> courses = new ArrayList<>(links.size());
        for (RouteCourse link : links) {
            CourseBrief brief = briefs.get(link.getCourseId());
            if (brief == null) {
                continue;
            }
            courses.add(new RouteDetailResponse.CourseItem(
                    brief.id(), brief.name(), brief.bvid(), brief.durationMinutes(), link.getSortOrder()));
        }
        return new RouteDetailResponse(
                card.id(), card.name(), card.icon(), card.subjectId(), card.subjectName(), card.subjectIcon(),
                card.targetEducation(), card.description(), card.status(), card.statusLabel(),
                card.courseCount(), card.totalDurationMinutes(), card.coursePreview(), courses);
    }

    /** 新建路线（A-R02）：仅基本信息，课程经 A-R07 单独追加；返回新 id 供弹窗第二步使用 */
    @Transactional
    public RouteCreateResponse create(RouteSaveRequest request) {
        ensureSubjectExists(request.subjectId());
        LearningRoute route = new LearningRoute();
        route.setName(request.name().trim());
        route.setSubjectId(request.subjectId());
        route.setIcon(emptyToNull(request.icon()));
        route.setTargetEducation(emptyToNull(request.targetEducation()));
        route.setDescription(emptyToNull(request.description()));
        route.setStatus(request.status() == null ? 1 : request.status());
        routeMapper.insert(route);
        return new RouteCreateResponse(route.getId());
    }

    /** 编辑路线（A-R03）：基本信息全量覆盖；status 缺省保持原值 */
    @Transactional
    public void update(Long id, RouteSaveRequest request) {
        LearningRoute route = requireRoute(id);
        ensureSubjectExists(request.subjectId());
        // 显式 set 支持写入 NULL（updateById 忽略 null 字段，无法清空图标/学历/描述）
        routeMapper.update(null, Wrappers.<LearningRoute>lambdaUpdate()
                .eq(LearningRoute::getId, id)
                .set(LearningRoute::getName, request.name().trim())
                .set(LearningRoute::getSubjectId, request.subjectId())
                .set(LearningRoute::getIcon, emptyToNull(request.icon()))
                .set(LearningRoute::getTargetEducation, emptyToNull(request.targetEducation()))
                .set(LearningRoute::getDescription, emptyToNull(request.description()))
                .set(LearningRoute::getStatus,
                        request.status() == null ? route.getStatus() : request.status()));
    }

    /** 启用/禁用（A-R04）：仅影响学员端可见性，不校验课程数 */
    @Transactional
    public void updateStatus(Long id, Integer status) {
        LearningRoute route = requireRoute(id);
        route.setStatus(status);
        routeMapper.updateById(route);
    }

    /** 删除路线（A-R05）：逻辑删除 + 级联逻辑删除 route_course（保留行）；完成记录留存 */
    @Transactional
    public void delete(Long id) {
        requireRoute(id);
        routeCourseMapper.cascadeDeleteByRouteId(id);
        routeMapper.deleteById(id);
    }

    /** 从课程库批量添加（A-R07）：已在线路中的幂等跳过，新课追加到末尾 */
    @Transactional
    public RouteAddCoursesResponse addCourses(Long id, List<Long> courseIds) {
        requireRoute(id);
        ensureUnique(courseIds);
        ensureCoursesExist(courseIds);

        Set<Long> activeIds = new HashSet<>();
        for (RouteCourse link : routeCourseMapper.selectActiveByRouteId(id)) {
            activeIds.add(link.getCourseId());
        }
        Map<Long, RouteCourse> anyRowsByCourse = new HashMap<>();
        for (RouteCourse link : routeCourseMapper.selectAnyByRouteId(id)) {
            anyRowsByCourse.put(link.getCourseId(), link);
        }

        int maxSort = routeCourseMapper.maxActiveSortOrder(id);
        int added = 0;
        int skipped = 0;
        for (Long courseId : courseIds) {
            if (activeIds.contains(courseId)) {
                skipped++;
                continue;
            }
            maxSort++;
            RouteCourse existing = anyRowsByCourse.get(courseId);
            if (existing != null) {
                // 曾移除的课程复活旧行（唯一键不含 delete_flag，重插会撞键）
                routeCourseMapper.reviveById(existing.getId(), maxSort);
            } else {
                RouteCourse link = new RouteCourse();
                link.setRouteId(id);
                link.setCourseId(courseId);
                link.setSortOrder(maxSort);
                routeCourseMapper.insert(link);
            }
            added++;
        }
        return new RouteAddCoursesResponse(added, skipped);
    }

    /** 从路线移除课程（A-R08）：行翻转 delete_flag；剩余课程 sort_order 不重排（空洞无碍） */
    @Transactional
    public void removeCourse(Long routeId, Long courseId) {
        requireRoute(routeId);
        RouteCourse target = routeCourseMapper.selectActiveByRouteId(routeId).stream()
                .filter(link -> link.getCourseId().equals(courseId))
                .findFirst()
                .orElseThrow(() -> BizException.of(ErrorCode.NOT_FOUND, "该课程不在此路线中"));
        routeCourseMapper.deleteById(target.getId());
    }

    /** 学习顺序重排（A-R09）：全量有序数组，与库中生效集合不一致 → 10000 */
    @Transactional
    public void sortCourses(Long id, List<Long> courseIds) {
        requireRoute(id);
        ensureUnique(courseIds);
        List<RouteCourse> links = routeCourseMapper.selectActiveByRouteId(id);
        if (courseIds.size() != links.size()) {
            throw BizException.of(ErrorCode.PARAM_INVALID, "课程列表与当前路线不一致，请刷新后重试");
        }
        Map<Long, RouteCourse> byCourse = new HashMap<>();
        for (RouteCourse link : links) {
            byCourse.put(link.getCourseId(), link);
        }
        for (int i = 0; i < courseIds.size(); i++) {
            RouteCourse link = byCourse.get(courseIds.get(i));
            if (link == null) {
                throw BizException.of(ErrorCode.PARAM_INVALID, "课程列表与当前路线不一致，请刷新后重试");
            }
            routeCourseMapper.updateSortOrder(link.getId(), i + 1);
        }
    }

    /** 学科字典（A-R10）：未删除学科按 sortOrder 升序，供表单下拉（页面只依赖 route:*） */
    public List<SubjectOption> subjectOptions() {
        return subjectService.listDict().stream()
                .map(d -> new SubjectOption(d.id(), d.name()))
                .toList();
    }

    /** 候选课程（A-R11）：本学科课程组 + 其他学科课程组（按主学科归组），added 标记已在线路中 */
    public RouteCandidatesResponse candidates(Long id, String keyword) {
        LearningRoute route = requireRoute(id);
        String safeKeyword = keyword == null || keyword.isBlank() ? null : keyword.trim();
        Map<Long, SubjectDictItem> subjects = subjectDict();
        Set<Long> addedIds = new HashSet<>();
        for (RouteCourse link : routeCourseMapper.selectActiveByRouteId(id)) {
            addedIds.add(link.getCourseId());
        }

        List<CourseCandidateItem> items = courseService.listCandidateItems().stream()
                .filter(item -> safeKeyword == null || item.name().contains(safeKeyword))
                .toList();

        List<CourseCandidateItem> main = new ArrayList<>();
        // 其他学科课程按主学科归组（保持课程 id 顺序），主学科为空 → 兜底组
        Map<Long, List<CourseCandidateItem>> othersBySubject = new LinkedHashMap<>();
        List<CourseCandidateItem> fallback = new ArrayList<>();
        for (CourseCandidateItem item : items) {
            if (item.subjectId() != null && item.subjectId().equals(route.getSubjectId())
                    || item.extraSubjectIds().contains(route.getSubjectId())) {
                main.add(item);
            } else if (item.subjectId() == null) {
                fallback.add(item);
            } else {
                othersBySubject.computeIfAbsent(item.subjectId(), k -> new ArrayList<>()).add(item);
            }
        }

        SubjectDictItem routeSubject = subjects.get(route.getSubjectId());
        List<RouteCandidatesResponse.Group> groups = new ArrayList<>();
        groups.add(new RouteCandidatesResponse.Group(
                route.getSubjectId(),
                routeSubject == null ? "" : routeSubject.name(),
                true,
                toCandidates(main, addedIds)));
        // 其他学科组按学科字典顺序；兜底组「其他学科」殿后
        Map<Long, Integer> subjectOrder = new HashMap<>();
        List<SubjectDictItem> dict = subjectService.listDict();
        for (int i = 0; i < dict.size(); i++) {
            subjectOrder.put(dict.get(i).id(), i);
        }
        othersBySubject.entrySet().stream()
                .sorted(Comparator.comparingInt(entry ->
                        subjectOrder.getOrDefault(entry.getKey(), Integer.MAX_VALUE)))
                .forEach(entry -> {
                    SubjectDictItem subject = subjects.get(entry.getKey());
                    groups.add(new RouteCandidatesResponse.Group(
                            entry.getKey(),
                            subject == null ? "" : subject.name(),
                            false,
                            toCandidates(entry.getValue(), addedIds)));
                });
        if (!fallback.isEmpty()) {
            groups.add(new RouteCandidatesResponse.Group(
                    null, "其他学科", false, toCandidates(fallback, addedIds)));
        }
        return new RouteCandidatesResponse(id, groups);
    }

    private List<RouteCandidatesResponse.Candidate> toCandidates(List<CourseCandidateItem> items,
                                                                 Set<Long> addedIds) {
        return items.stream()
                .map(item -> new RouteCandidatesResponse.Candidate(
                        item.id(), item.name(), item.bvid(), item.durationMinutes(),
                        addedIds.contains(item.id())))
                .toList();
    }

    // ---------- 内部工具 ----------

    private RouteCardResponse toCard(LearningRoute route,
                                     Map<Long, SubjectDictItem> subjects,
                                     List<RouteCourse> links,
                                     Map<Long, CourseBrief> briefs) {
        SubjectDictItem subject = subjects.get(route.getSubjectId());
        long totalDuration = 0;
        List<RouteCardResponse.CoursePreviewItem> preview = new ArrayList<>();
        for (RouteCourse link : links) {
            CourseBrief brief = briefs.get(link.getCourseId());
            if (brief == null) {
                continue;
            }
            totalDuration += brief.durationMinutes() == null ? 0 : brief.durationMinutes();
            if (preview.size() < PREVIEW_LIMIT) {
                preview.add(new RouteCardResponse.CoursePreviewItem(
                        brief.id(), brief.name(), brief.bvid(), brief.durationMinutes()));
            }
        }
        long courseCount = links.stream().map(RouteCourse::getCourseId).filter(briefs::containsKey).count();
        return new RouteCardResponse(
                route.getId(), route.getName(), route.getIcon(),
                route.getSubjectId(),
                subject == null ? "" : subject.name(),
                subject == null ? null : subject.icon(),
                route.getTargetEducation(), route.getDescription(),
                route.getStatus(), route.getStatus() != null && route.getStatus() == 1 ? "已启用" : "已禁用",
                courseCount, totalDuration, preview);
    }

    private Map<Long, SubjectDictItem> subjectDict() {
        Map<Long, SubjectDictItem> map = new HashMap<>();
        for (SubjectDictItem item : subjectService.listDict()) {
            map.put(item.id(), item);
        }
        return map;
    }

    private Map<Long, CourseBrief> briefMap(List<RouteCourse> links) {
        List<Long> courseIds = links.stream().map(RouteCourse::getCourseId).distinct().toList();
        Map<Long, CourseBrief> map = new HashMap<>();
        for (CourseBrief brief : courseService.listBriefByIds(courseIds)) {
            map.put(brief.id(), brief);
        }
        return map;
    }

    private void ensureSubjectExists(Long subjectId) {
        boolean exists = subjectService.listDict().stream().anyMatch(d -> d.id().equals(subjectId));
        if (!exists) {
            throw BizException.of(ErrorCode.PARAM_INVALID, "所选学科不存在");
        }
    }

    private void ensureCoursesExist(List<Long> courseIds) {
        Set<Long> found = new HashSet<>();
        for (CourseBrief brief : courseService.listBriefByIds(courseIds)) {
            found.add(brief.id());
        }
        for (Long courseId : courseIds) {
            if (!found.contains(courseId)) {
                throw BizException.of(ErrorCode.NOT_FOUND, "课程不存在或已被删除");
            }
        }
    }

    private void ensureUnique(List<Long> courseIds) {
        if (new HashSet<>(courseIds).size() != courseIds.size()) {
            throw BizException.of(ErrorCode.PARAM_INVALID, "课程ID不能重复");
        }
    }

    private LearningRoute requireRoute(Long id) {
        LearningRoute route = routeMapper.selectById(id);
        if (route == null) {
            throw BizException.of(ErrorCode.NOT_FOUND, "学习路线不存在");
        }
        return route;
    }

    private static String emptyToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    /** 学科下拉选项（A-R10） */
    public record SubjectOption(Long id, String name) {
    }
}
