package com.yunshu.zhixue.modules.subject.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.yunshu.zhixue.common.exception.BizException;
import com.yunshu.zhixue.common.exception.ErrorCode;
import com.yunshu.zhixue.modules.subject.dto.PortalStageItem;
import com.yunshu.zhixue.modules.subject.dto.PortalSubjectItem;
import com.yunshu.zhixue.modules.subject.dto.SortRequest;
import com.yunshu.zhixue.modules.subject.dto.SubjectCardResponse;
import com.yunshu.zhixue.modules.subject.dto.SubjectSaveRequest;
import com.yunshu.zhixue.modules.subject.dto.SubjectStatsResponse;
import com.yunshu.zhixue.modules.subject.entity.Stage;
import com.yunshu.zhixue.modules.subject.entity.Subject;
import com.yunshu.zhixue.modules.subject.mapper.StageMapper;
import com.yunshu.zhixue.modules.subject.mapper.SubjectMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * 学科服务（04 §5.3 A-S01~A-S06）。
 *
 * <p>统计与卡片均为宽口径（只排除逻辑删除）；卡片计数批量分组取回，避免 N+1。
 * 删除为阻断式（03 §6 / P13-01）：存在阶段/题目/课程/路线关联一律 30007，需先处理关联内容。
 */
@Service
@RequiredArgsConstructor
public class SubjectService {

    private final SubjectMapper subjectMapper;
    private final StageMapper stageMapper;

    /** 学科字典（id + 名称 + 图标，sortOrder 升序）：供课程库/学习路线等模块经 Service 接口获取（02 §3.2 不跨模块直连 Mapper） */
    public List<com.yunshu.zhixue.modules.subject.dto.SubjectDictItem> listDict() {
        return subjectMapper.selectList(Wrappers.<Subject>lambdaQuery()
                        .orderByAsc(Subject::getSortOrder).orderByAsc(Subject::getId)).stream()
                .map(s -> new com.yunshu.zhixue.modules.subject.dto.SubjectDictItem(s.getId(), s.getName(), s.getIcon()))
                .toList();
    }

    /** P-B01 学科列表（公开）：全部未删除学科按 sortOrder 升序，附启用阶段数 */
    public List<PortalSubjectItem> listPortalSubjects() {
        Map<Long, Long> stageCounts = new HashMap<>();
        for (StageMapper.StageCount count : stageMapper.countEnabledStagesGroupBySubject()) {
            stageCounts.put(count.stageId(), count.cnt());
        }
        return subjectMapper.selectList(Wrappers.<Subject>lambdaQuery()
                        .orderByAsc(Subject::getSortOrder).orderByAsc(Subject::getId)).stream()
                .map(s -> new PortalSubjectItem(s.getId(), s.getName(), s.getIcon(),
                        s.getDescription(),
                        stageCounts.getOrDefault(s.getId(), 0L), s.getSortOrder()))
                .toList();
    }

    /** P-B02 阶段列表（公开）：学科下的启用阶段按 sortOrder 升序，附已上架题目数 */
    public List<PortalStageItem> listPortalStages(Long subjectId) {
        boolean exists = subjectMapper.selectById(subjectId) != null;
        if (!exists) {
            throw BizException.of(ErrorCode.NOT_FOUND, "学科不存在");
        }
        Map<Long, Long> questionCounts = new HashMap<>();
        for (StageMapper.StageCount count : stageMapper.countPublishedQuestionsGroupByStage()) {
            questionCounts.put(count.stageId(), count.cnt());
        }
        return stageMapper.selectList(Wrappers.<Stage>lambdaQuery()
                        .eq(Stage::getSubjectId, subjectId)
                        .eq(Stage::getStatus, 1)
                        .orderByAsc(Stage::getSortOrder).orderByAsc(Stage::getId)).stream()
                .map(st -> new PortalStageItem(st.getId(), st.getName(), st.getIcon(),
                        questionCounts.getOrDefault(st.getId(), 0L), st.getSortOrder()))
                .toList();
    }

    /** 统计卡（A-S01）：总学科数/有阶段学科/阶段总数/题目总数 */
    public SubjectStatsResponse stats() {
        Long subjectCount = subjectMapper.selectCount(Wrappers.<Subject>lambdaQuery());
        Long stageCount = stageMapper.selectCount(Wrappers.<Stage>lambdaQuery());
        return new SubjectStatsResponse(
                subjectCount == null ? 0 : subjectCount,
                subjectMapper.countSubjectsWithStage(),
                stageCount == null ? 0 : stageCount,
                subjectMapper.countAllQuestions());
    }

    /** 学科卡片列表（A-S02）：全量、按 sortOrder 升序，附阶段列表（含禁用阶段） */
    public List<SubjectCardResponse> list() {
        List<Subject> subjects = subjectMapper.selectList(Wrappers.<Subject>lambdaQuery()
                .orderByAsc(Subject::getSortOrder).orderByAsc(Subject::getId));
        if (subjects.isEmpty()) {
            return List.of();
        }

        // 阶段一次取回、内存分组；计数均批量分组取回（避免 N+1）
        List<Stage> stages = stageMapper.selectList(Wrappers.<Stage>lambdaQuery()
                .orderByAsc(Stage::getSortOrder).orderByAsc(Stage::getId));
        Map<Long, List<Stage>> stagesBySubject = new HashMap<>();
        for (Stage stage : stages) {
            stagesBySubject.computeIfAbsent(stage.getSubjectId(), k -> new ArrayList<>()).add(stage);
        }
        Map<Long, Long> stageQuestionCounts = new HashMap<>();
        for (StageMapper.StageCount count : stageMapper.countQuestionsGroupByStage()) {
            stageQuestionCounts.put(count.stageId(), count.cnt());
        }
        Map<Long, Long> subjectQuestionCounts = new HashMap<>();
        Map<Long, Long> courseCounts = new HashMap<>();
        Map<Long, Long> routeCounts = new HashMap<>();
        for (SubjectMapper.SubjectCount count : subjectMapper.countQuestionsGroupBySubject()) {
            subjectQuestionCounts.put(count.subjectId(), count.cnt());
        }
        for (SubjectMapper.SubjectCount count : subjectMapper.countCoursesGroupBySubject()) {
            courseCounts.put(count.subjectId(), count.cnt());
        }
        for (SubjectMapper.SubjectCount count : subjectMapper.countRoutesGroupBySubject()) {
            routeCounts.put(count.subjectId(), count.cnt());
        }

        List<SubjectCardResponse> cards = new ArrayList<>(subjects.size());
        for (Subject subject : subjects) {
            List<SubjectCardResponse.StageItem> items = stagesBySubject
                    .getOrDefault(subject.getId(), List.of()).stream()
                    .map(stage -> new SubjectCardResponse.StageItem(
                            stage.getId(), stage.getName(), stage.getIcon(),
                            stage.getSortOrder(), stage.getStatus(),
                            stageQuestionCounts.getOrDefault(stage.getId(), 0L)))
                    .toList();
            cards.add(new SubjectCardResponse(
                    subject.getId(), subject.getName(), subject.getIcon(),
                    subject.getDescription(), subject.getThemeColor(), subject.getSortOrder(),
                    courseCounts.getOrDefault(subject.getId(), 0L),
                    routeCounts.getOrDefault(subject.getId(), 0L),
                    subjectQuestionCounts.getOrDefault(subject.getId(), 0L),
                    items));
        }
        return cards;
    }

    /** 新增学科（A-S03）：名称唯一（含逻辑删除行）；sortOrder 缺省排到末位 */
    @Transactional
    public void create(SubjectSaveRequest request) {
        ensureNameAvailable(request.name(), null);
        Subject subject = new Subject();
        subject.setName(request.name().trim());
        subject.setIcon(request.icon().trim());
        subject.setDescription(request.description().trim());
        subject.setThemeColor(request.themeColor());
        subject.setSortOrder(request.sortOrder() != null ? request.sortOrder() : nextSortOrder());
        subjectMapper.insert(subject);
    }

    /** 编辑学科（A-S04） */
    @Transactional
    public void update(Long id, SubjectSaveRequest request) {
        Subject subject = requireSubject(id);
        ensureNameAvailable(request.name(), id);
        subject.setName(request.name().trim());
        subject.setIcon(request.icon().trim());
        subject.setDescription(request.description().trim());
        subject.setThemeColor(request.themeColor());
        if (request.sortOrder() != null) {
            subject.setSortOrder(request.sortOrder());
        }
        subjectMapper.updateById(subject);
    }

    /** 上移/下移（A-S05）：逐次一格，首/末位再移动为空操作 */
    @Transactional
    public void sort(SortRequest request) {
        List<Subject> ordered = subjectMapper.selectList(Wrappers.<Subject>lambdaQuery()
                .orderByAsc(Subject::getSortOrder).orderByAsc(Subject::getId));
        int index = indexOf(ordered, request.id());
        if (index < 0) {
            throw BizException.of(ErrorCode.NOT_FOUND, "学科不存在");
        }
        int neighbor = "up".equals(request.move()) ? index - 1 : index + 1;
        if (neighbor < 0 || neighbor >= ordered.size()) {
            return;
        }
        Subject current = ordered.get(index);
        Subject other = ordered.get(neighbor);
        if (Objects.equals(current.getSortOrder(), other.getSortOrder())) {
            // 排序号相同时展示顺序由 id 兜底，仅交换值不生效：先重排去重再交换
            for (int i = 0; i < ordered.size(); i++) {
                ordered.get(i).setSortOrder(i + 1);
                subjectMapper.updateById(ordered.get(i));
            }
        }
        Integer tmp = current.getSortOrder();
        current.setSortOrder(other.getSortOrder());
        other.setSortOrder(tmp);
        subjectMapper.updateById(current);
        subjectMapper.updateById(other);
    }

    /** 删除学科（A-S06）：存在任一关联即 30007，需先处理关联内容（P13-01 确认） */
    @Transactional
    public void delete(Long id) {
        requireSubject(id);
        long stageCount = subjectMapper.countStagesBySubject(id);
        long questionCount = subjectMapper.countQuestionsBySubject(id);
        long courseCount = subjectMapper.countCoursesBySubject(id);
        long routeCount = subjectMapper.countRoutesBySubject(id);
        if (stageCount + questionCount + courseCount + routeCount > 0) {
            List<String> parts = new ArrayList<>();
            if (stageCount > 0) parts.add(stageCount + " 个阶段");
            if (questionCount > 0) parts.add(questionCount + " 道题目");
            if (courseCount > 0) parts.add(courseCount + " 门关联课程");
            if (routeCount > 0) parts.add(routeCount + " 条学习路线");
            throw BizException.of(ErrorCode.REFERENCED_NOT_DELETABLE,
                    "该学科下仍有 " + String.join("、", parts) + "，需先处理关联内容");
        }
        subjectMapper.deleteById(id);
    }

    /** 名称唯一性：已删除同名亦占用（03 §6），冲突提示区分现用/历史占用 */
    private void ensureNameAvailable(String name, Long excludeId) {
        if (subjectMapper.countAnyByName(name, excludeId) > 0) {
            Long live = subjectMapper.selectCount(Wrappers.<Subject>lambdaQuery()
                    .eq(Subject::getName, name));
            throw BizException.of(ErrorCode.NAME_DUPLICATED, live != null && live > 0
                    ? "学科名称已存在"
                    : "该名称曾被使用，如需恢复请先联系管理员恢复原记录");
        }
    }

    private Subject requireSubject(Long id) {
        Subject subject = subjectMapper.selectById(id);
        if (subject == null) {
            throw BizException.of(ErrorCode.NOT_FOUND, "学科不存在");
        }
        return subject;
    }

    /** 全学科下一个可用排序号（缺省排末位） */
    private int nextSortOrder() {
        Subject latest = subjectMapper.selectOne(Wrappers.<Subject>lambdaQuery()
                .orderByDesc(Subject::getSortOrder).last("LIMIT 1"));
        int max = latest == null || latest.getSortOrder() == null ? 0 : latest.getSortOrder();
        return max + 1;
    }

    private static int indexOf(List<Subject> ordered, Long id) {
        for (int i = 0; i < ordered.size(); i++) {
            if (ordered.get(i).getId().equals(id)) {
                return i;
            }
        }
        return -1;
    }
}
