package com.yunshu.zhixue.modules.course.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.yunshu.zhixue.common.constant.AppConstants;
import com.yunshu.zhixue.common.exception.BizException;
import com.yunshu.zhixue.common.exception.ErrorCode;
import com.yunshu.zhixue.common.response.PageResult;
import com.yunshu.zhixue.modules.course.dto.CourseBrief;
import com.yunshu.zhixue.modules.course.dto.CourseCandidateItem;
import com.yunshu.zhixue.modules.course.dto.CourseRow;
import com.yunshu.zhixue.modules.course.dto.CourseSaveRequest;
import com.yunshu.zhixue.modules.course.dto.CourseStatsResponse;
import com.yunshu.zhixue.modules.course.entity.Course;
import com.yunshu.zhixue.modules.course.entity.CourseSubject;
import com.yunshu.zhixue.modules.course.mapper.CourseMapper;
import com.yunshu.zhixue.modules.course.mapper.CourseSubjectMapper;
import com.yunshu.zhixue.modules.subject.dto.SubjectDictItem;
import com.yunshu.zhixue.modules.subject.service.SubjectService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 课程库服务（04 §5.4 A-C01~A-C05）。
 *
 * <p>课程-学科为主学科 + course_subject 额外学科（D3-1）；`subjectIds` 有序数组第一个为主学科。
 * 删除为阻断式：被学习路线引用即 30007（覆盖导入放行、删除仍拦截，P13-02）。
 * 关联学科编辑按差量对齐（03 §4.4：命中行复活/多余行逻辑删除/新行插入），不可先全删再全插。
 */
@Service
@RequiredArgsConstructor
public class CourseService {

    public static final int SOURCE_BILIBILI = 1;
    public static final int SOURCE_OTHER = 2;

    private final CourseMapper courseMapper;
    private final CourseSubjectMapper courseSubjectMapper;
    private final SubjectService subjectService;

    /** 课程简要信息批量取回（供学习路线模块，02 §3.2 只经 Service 接口与 DTO 交互） */
    public List<CourseBrief> listBriefByIds(java.util.Collection<Long> ids) {
        if (ids == null || ids.isEmpty()) {
            return List.of();
        }
        return courseMapper.selectBatchIds(ids).stream()
                .map(c -> new CourseBrief(c.getId(), c.getName(), c.getBvid(), c.getDurationMinutes(),
                        c.getSource(), c.getCoverUrl()))
                .toList();
    }

    /** 全量课程候选条目（供学习路线「从课程库添加」分组；含主学科与关联学科） */
    public List<CourseCandidateItem> listCandidateItems() {
        List<Course> courses = courseMapper.selectList(Wrappers.<Course>lambdaQuery()
                .orderByAsc(Course::getId));
        if (courses.isEmpty()) {
            return List.of();
        }
        List<Long> courseIds = courses.stream().map(Course::getId).toList();
        Map<Long, List<Long>> extrasByCourse = new HashMap<>();
        for (CourseSubject link : courseSubjectMapper.selectAnyByCourseIds(courseIds)) {
            if (link.getDeleteFlag() != null && link.getDeleteFlag() == 1) {
                continue;
            }
            extrasByCourse.computeIfAbsent(link.getCourseId(), k -> new ArrayList<>()).add(link.getSubjectId());
        }
        return courses.stream()
                .map(c -> new CourseCandidateItem(c.getId(), c.getName(), c.getBvid(),
                        c.getDurationMinutes(), c.getSubjectId(),
                        extrasByCourse.getOrDefault(c.getId(), List.of())))
                .toList();
    }

    /** 统计卡（A-C01）：课程总数/总时长（小时）/关联学科数（「其他学科」不计入） */
    public CourseStatsResponse stats() {
        Long courseCount = courseMapper.selectCount(Wrappers.<Course>lambdaQuery());
        List<CourseStatsResponse.SubjectItem> subjects = subjectService.listDict().stream()
                .map(d -> new CourseStatsResponse.SubjectItem(d.id(), d.name()))
                .toList();
        return new CourseStatsResponse(
                courseCount == null ? 0 : courseCount,
                courseMapper.sumDurationMinutes() / 60,
                courseMapper.countRelatedSubjects(),
                subjects);
    }

    /** 课程列表（A-C02）：分页；导入批次在前（sort_order 升序）、非导入批次最新在前（id 倒序） */
    public PageResult<CourseRow> list(String keyword, Long subjectId, Integer source,
                                      Long page, Long pageSize) {
        long safePage = page == null || page < 1 ? AppConstants.DEFAULT_PAGE : page;
        long safeSize = pageSize == null || pageSize < 1 ? AppConstants.DEFAULT_PAGE_SIZE
                : Math.min(pageSize, AppConstants.MAX_PAGE_SIZE);

        String safeKeyword = keyword == null || keyword.isBlank() ? null : keyword.trim();
        Page<Course> result = courseMapper.selectCoursePage(
                new Page<>(safePage, safeSize), safeKeyword, subjectId, source);
        if (result.getRecords().isEmpty()) {
            return PageResult.of(List.of(), result.getTotal(), safePage, safeSize);
        }

        // 学科名与关联关系批量取回（避免 N+1）
        Map<Long, String> subjectNames = new HashMap<>();
        for (SubjectDictItem item : subjectService.listDict()) {
            subjectNames.put(item.id(), item.name());
        }
        List<Long> courseIds = result.getRecords().stream().map(Course::getId).toList();
        Map<Long, List<CourseSubject>> extrasByCourse = new LinkedHashMap<>();
        for (CourseSubject link : courseSubjectMapper.selectAnyByCourseIds(courseIds)) {
            if (link.getDeleteFlag() != null && link.getDeleteFlag() == 1) {
                continue;
            }
            extrasByCourse.computeIfAbsent(link.getCourseId(), k -> new ArrayList<>()).add(link);
        }

        List<CourseRow> rows = result.getRecords().stream()
                .map(course -> toRow(course, subjectNames, extrasByCourse))
                .toList();
        return PageResult.of(rows, result.getTotal(), safePage, safeSize);
    }

    /** 新增课程（A-C03）：subjectIds 第一个为主学科；bvid 同库唯一（含逻辑删除行） */
    @Transactional
    public void create(CourseSaveRequest request) {
        ensureBvidAvailable(request.bvid(), null);
        Course course = new Course();
        applyRequest(course, request);
        courseMapper.insert(course);
        applySubjectLinks(course, request.subjectIds());
    }

    /** 编辑课程（A-C04，PUT 整体替换）：subjectIds 缺省/null=不修改，[]=清空（主学科置「其他学科」） */
    @Transactional
    public void update(Long id, CourseSaveRequest request) {
        Course course = requireCourse(id);
        ensureBvidAvailable(request.bvid(), id);
        // 显式 set 以支持写入 NULL（updateById 忽略 null 字段，无法清空封面/链接/BV号）
        courseMapper.update(null, Wrappers.<Course>lambdaUpdate()
                .eq(Course::getId, id)
                .set(Course::getName, request.name().trim())
                .set(Course::getBvid, emptyToNull(request.bvid()))
                .set(Course::getCoverUrl, emptyToNull(request.coverUrl()))
                .set(Course::getDurationMinutes, request.durationMinutes())
                .set(Course::getSource, request.source() == null ? SOURCE_BILIBILI : request.source())
                .set(Course::getLink, emptyToNull(request.link())));
        if (request.subjectIds() != null) {
            applySubjectLinks(course, request.subjectIds());
        }
    }

    /** 删除课程（A-C05）：被学习路线引用即 30007，需先从路线中移除 */
    @Transactional
    public void delete(Long id) {
        requireCourse(id);
        long routeCount = courseMapper.countRoutesReferencing(id);
        if (routeCount > 0) {
            throw BizException.of(ErrorCode.REFERENCED_NOT_DELETABLE,
                    "该课程已被 " + routeCount + " 条学习路线引用，需先从路线中移除");
        }
        courseMapper.deleteById(id);
    }

    /** 主学科与关联学科落库：主学科落 course.subject_id，其余差量对齐 course_subject */
    private void applySubjectLinks(Course course, List<Long> subjectIds) {
        Long primaryId = null;
        Set<Long> extraIds = new LinkedHashSet<>();
        if (subjectIds != null) {
            for (Long subjectId : subjectIds) {
                if (subjectId == null) {
                    continue;
                }
                if (primaryId == null) {
                    primaryId = subjectId;
                } else if (!subjectId.equals(primaryId)) {
                    extraIds.add(subjectId);
                }
            }
        }
        final Long finalPrimaryId = primaryId;
        if (finalPrimaryId != null && subjectService.listDict().stream()
                .noneMatch(d -> d.id().equals(finalPrimaryId))) {
            throw BizException.of(ErrorCode.PARAM_INVALID, "所选学科不存在");
        }
        // 显式 set 支持写入 NULL（主学科清空 =「其他学科」兜底）
        courseMapper.update(null, Wrappers.<Course>lambdaUpdate()
                .eq(Course::getId, course.getId())
                .set(Course::getSubjectId, primaryId));
        syncExtraSubjects(course.getId(), extraIds);
    }

    /** course_subject 差量对齐（03 §4.4）：命中行复活、多余行逻辑删除、缺的插入，避免撞唯一键 */
    private void syncExtraSubjects(Long courseId, Set<Long> desiredIds) {
        Set<Long> matched = new HashSet<>();
        for (CourseSubject existing : courseSubjectMapper.selectAnyByCourseId(courseId)) {
            if (desiredIds.contains(existing.getSubjectId())) {
                matched.add(existing.getSubjectId());
                if (existing.getDeleteFlag() != null && existing.getDeleteFlag() == 1) {
                    courseSubjectMapper.reviveById(existing.getId());
                }
            } else if (existing.getDeleteFlag() == null || existing.getDeleteFlag() == 0) {
                courseSubjectMapper.deleteById(existing.getId());
            }
        }
        for (Long subjectId : desiredIds) {
            if (!matched.contains(subjectId)) {
                CourseSubject link = new CourseSubject();
                link.setCourseId(courseId);
                link.setSubjectId(subjectId);
                courseSubjectMapper.insert(link);
            }
        }
    }

    private void applyRequest(Course course, CourseSaveRequest request) {
        course.setName(request.name().trim());
        course.setBvid(emptyToNull(request.bvid()));
        course.setCoverUrl(emptyToNull(request.coverUrl()));
        course.setDurationMinutes(request.durationMinutes());
        course.setSource(request.source() == null ? SOURCE_BILIBILI : request.source());
        course.setLink(emptyToNull(request.link()));
    }

    /** bvid 唯一性（含逻辑删除行，03 §6）：冲突提示区分现用/历史占用 */
    private void ensureBvidAvailable(String bvid, Long excludeId) {
        String normalized = emptyToNull(bvid);
        if (normalized == null) {
            return;
        }
        if (courseMapper.countAnyByBvid(normalized, excludeId) > 0) {
            Long live = courseMapper.selectCount(Wrappers.<Course>lambdaQuery()
                    .eq(Course::getBvid, normalized));
            throw BizException.of(ErrorCode.NAME_DUPLICATED, live != null && live > 0
                    ? "BV号已存在"
                    : "该BV号曾被使用，如需恢复请先联系管理员恢复原记录");
        }
    }

    private CourseRow toRow(Course course, Map<Long, String> subjectNames,
                            Map<Long, List<CourseSubject>> extrasByCourse) {
        List<CourseRow.SubjectRef> subjects = new ArrayList<>();
        if (course.getSubjectId() != null) {
            subjects.add(new CourseRow.SubjectRef(
                    course.getSubjectId(), subjectNames.get(course.getSubjectId())));
        }
        for (CourseSubject link : extrasByCourse.getOrDefault(course.getId(), List.of())) {
            subjects.add(new CourseRow.SubjectRef(link.getSubjectId(), subjectNames.get(link.getSubjectId())));
        }
        return new CourseRow(
                course.getId(), course.getName(), course.getCoverUrl(), course.getDurationMinutes(),
                course.getBvid(), course.getSource(), course.getLink(), course.getSubjectId(), subjects);
    }

    private Course requireCourse(Long id) {
        Course course = courseMapper.selectById(id);
        if (course == null) {
            throw BizException.of(ErrorCode.NOT_FOUND, "课程不存在");
        }
        return course;
    }

    private static String emptyToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
