package com.yunshu.zhixue.modules.study.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.yunshu.zhixue.common.constant.AppConstants;
import com.yunshu.zhixue.common.exception.BizException;
import com.yunshu.zhixue.common.exception.ErrorCode;
import com.yunshu.zhixue.common.response.PageResult;
import com.yunshu.zhixue.common.util.TimeUtil;
import com.yunshu.zhixue.modules.question.dto.PracticeQuestionData;
import com.yunshu.zhixue.modules.question.service.QuestionService;
import com.yunshu.zhixue.modules.study.dto.PracticeStartResponse;
import com.yunshu.zhixue.modules.study.dto.WrongBookItem;
import com.yunshu.zhixue.modules.study.dto.WrongStatsResponse;
import com.yunshu.zhixue.modules.study.entity.WrongQuestion;
import com.yunshu.zhixue.modules.study.mapper.WrongQuestionMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * 错题本服务（04 §4.5 P-W01~P-W05，需求 §3.6）。
 *
 * <p>错题行归 study 模块；题目内容/选项/答案经 question 模块 Service 取数（02 §3.2），
 * 题目已删除的幽灵错题行在统计与列表中一律排除（join 生效题目，口径同 P-B03）。
 * 标记已掌握仅 status=1 → 2；移除为逻辑删除、不删除题目本身。
 */
@Service
@RequiredArgsConstructor
public class WrongBookService {

    /** 答对进入已掌握的纠正次数阈值（P-P02 规则④） */
    private static final int MASTER_THRESHOLD = 3;

    private final WrongQuestionMapper wrongQuestionMapper;
    private final QuestionService questionService;
    private final PracticeService practiceService;

    /** P-W01 错题统计：四卡 + 待复习中错误次数最多的 Top3 */
    public WrongStatsResponse stats(Long studentId) {
        List<WrongQuestion> active = activeRows(studentId);
        int total = active.size();
        int mastered = 0;
        for (WrongQuestion row : active) {
            if (isMastered(row)) {
                mastered++;
            }
        }
        int toReview = total - mastered;
        int rate = total == 0 ? 0 : (int) Math.round(mastered * 100.0 / total);

        Map<Long, PracticeQuestionData> data = questionMap(active);
        List<WrongStatsResponse.TopItem> top3 = active.stream()
                .filter(r -> !isMastered(r))
                .sorted(Comparator
                        .comparingInt(WrongQuestion::getErrorCount).reversed()
                        .thenComparing(WrongQuestion::getLastWrongAt,
                                Comparator.nullsLast(Comparator.reverseOrder()))
                        .thenComparing(WrongQuestion::getId))
                .limit(3)
                .map(r -> {
                    PracticeQuestionData q = data.get(r.getQuestionId());
                    return q == null ? null
                            : new WrongStatsResponse.TopItem(r.getQuestionId(), q.content(),
                                    r.getErrorCount());
                })
                .filter(Objects::nonNull)
                .toList();
        return new WrongStatsResponse(total, toReview, mastered, rate, top3);
    }

    /** P-W02 错题列表：状态/题型/近 N 天筛选 + 最近答错或错误次数排序 + 分页 */
    public PageResult<WrongBookItem> list(Long studentId, Integer status, Integer type,
                                          Integer days, String sort, Long page, Long pageSize) {
        long safePage = page == null || page < 1 ? AppConstants.DEFAULT_PAGE : page;
        long safeSize = pageSize == null || pageSize < 1 ? AppConstants.DEFAULT_PAGE_SIZE
                : Math.min(pageSize, AppConstants.MAX_PAGE_SIZE);
        Integer safeStatus = status != null && (status == 1 || status == 2) ? status : null;
        Integer safeType = type != null && type >= 1 && type <= 4 ? type : null;
        Integer safeDays = days != null && (days == 7 || days == 30) ? days : null;
        String safeSort = "count".equals(sort) ? "count" : "recent";

        Page<WrongQuestionMapper.WrongBookRow> result = wrongQuestionMapper.selectWrongBookPage(
                new Page<>(safePage, safeSize), studentId, safeStatus, safeType, safeDays, safeSort);
        if (result.getRecords().isEmpty()) {
            return PageResult.of(List.of(), result.getTotal(), safePage, safeSize);
        }

        List<Long> questionIds = result.getRecords().stream()
                .map(WrongQuestionMapper.WrongBookRow::questionId)
                .toList();
        Map<Long, PracticeQuestionData> data = questionMap(questionIds);
        List<WrongBookItem> items = new ArrayList<>(result.getRecords().size());
        for (WrongQuestionMapper.WrongBookRow row : result.getRecords()) {
            PracticeQuestionData q = data.get(row.questionId());
            if (q == null) {
                continue;
            }
            items.add(new WrongBookItem(
                    row.id(), row.questionId(), q.type(), q.content(), optionItems(q),
                    questionService.displayAnswer(q), row.lastAnswer(), q.analysis(),
                    row.errorCount(), row.correctedCount(), row.status(),
                    TimeUtil.toDisplay(row.lastWrongAt())));
        }
        return PageResult.of(items, result.getTotal(), safePage, safeSize);
    }

    /**
     * P-W03 错题重做组卷：复用 P-P01 题目卡口径（source=wrong_redo），
     * 按请求 ids 顺序出卷（保持勾选/点入顺序），不可见题目剔除；池空 → 20009。
     */
    public PracticeStartResponse redoStart(Long studentId, List<Long> ids) {
        List<Long> questionIds = ids.stream()
                .filter(Objects::nonNull)
                .distinct()
                .toList();
        if (questionIds.isEmpty()) {
            throw BizException.of(ErrorCode.PARAM_INVALID, "ids 不能为空");
        }
        List<WrongQuestion> rows = wrongQuestionMapper.selectList(
                Wrappers.<WrongQuestion>lambdaQuery()
                        .eq(WrongQuestion::getStudentId, studentId)
                        .in(WrongQuestion::getQuestionId, questionIds));
        if (rows.isEmpty()) {
            throw BizException.of(ErrorCode.QUESTION_POOL_INSUFFICIENT, "无待复习的错题");
        }
        Set<Long> owned = new LinkedHashSet<>();
        for (WrongQuestion row : rows) {
            owned.add(row.getQuestionId());
        }
        Map<Long, PracticeQuestionData> data = questionMap(rows);
        List<PracticeQuestionData> ordered = new ArrayList<>();
        for (Long questionId : questionIds) {
            if (!owned.contains(questionId)) {
                continue;
            }
            PracticeQuestionData q = data.get(questionId);
            if (q != null) {
                ordered.add(q);
            }
        }
        if (ordered.isEmpty()) {
            throw BizException.of(ErrorCode.QUESTION_POOL_INSUFFICIENT, "无待复习的错题");
        }
        return practiceService.buildStartResponse(null, "错题重做", ordered);
    }

    /** P-W04 标记已掌握：仅 status=1 → 2；已掌握重复标记幂等；目标不存在/非本人 → 20011 */
    @Transactional
    public void mastered(Long studentId, Long id) {
        WrongQuestion row = requireOwn(studentId, id);
        if (row.getStatus() == null || row.getStatus() == 1) {
            row.setStatus(2);
            wrongQuestionMapper.updateById(row);
        }
    }

    /** P-W05 移除错题：逻辑删除错题记录（不删除题目本身）；目标不存在/非本人 → 20011 */
    @Transactional
    public void remove(Long studentId, Long id) {
        WrongQuestion row = requireOwn(studentId, id);
        wrongQuestionMapper.deleteById(row.getId());
    }

    // ---------- 内部工具 ----------

    /** 学员全部错题行（实体查询，逻辑删除自动过滤） */
    private List<WrongQuestion> ownRows(Long studentId) {
        return wrongQuestionMapper.selectList(Wrappers.<WrongQuestion>lambdaQuery()
                .eq(WrongQuestion::getStudentId, studentId)
                .orderByDesc(WrongQuestion::getId));
    }

    /** 生效错题行：题目仍可见（已上架 + 阶段启用 + 学科未删除）才计入统计/列表 */
    private List<WrongQuestion> activeRows(Long studentId) {
        List<WrongQuestion> rows = ownRows(studentId);
        if (rows.isEmpty()) {
            return List.of();
        }
        Set<Long> visible = visibleQuestionIds(rows);
        return rows.stream()
                .filter(r -> visible.contains(r.getQuestionId()))
                .toList();
    }

    /** 批量取题目数据（一次查询，避免 N+1） */
    private Map<Long, PracticeQuestionData> questionMap(List<?> rows) {
        Set<Long> ids = new LinkedHashSet<>();
        for (Object row : rows) {
            if (row instanceof WrongQuestion wrong) {
                ids.add(wrong.getQuestionId());
            } else if (row instanceof Long questionId) {
                ids.add(questionId);
            }
        }
        Map<Long, PracticeQuestionData> map = new HashMap<>();
        if (ids.isEmpty()) {
            return map;
        }
        for (PracticeQuestionData data : questionService.listVisibleByIds(ids)) {
            map.put(data.id(), data);
        }
        return map;
    }

    private Set<Long> visibleQuestionIds(List<WrongQuestion> rows) {
        Set<Long> ids = new LinkedHashSet<>();
        for (WrongQuestion row : rows) {
            ids.add(row.getQuestionId());
        }
        return questionService.listVisibleByIds(ids).stream()
                .map(PracticeQuestionData::id)
                .collect(java.util.stream.Collectors.toSet());
    }

    private List<WrongBookItem.OptionItem> optionItems(PracticeQuestionData data) {
        return data.options().stream()
                .map(o -> new WrongBookItem.OptionItem(o.key(), o.text()))
                .toList();
    }

    private boolean isMastered(WrongQuestion row) {
        return row.getStatus() != null && row.getStatus() == 2;
    }

    private WrongQuestion requireOwn(Long studentId, Long id) {
        WrongQuestion row = id == null ? null : wrongQuestionMapper.selectById(id);
        if (row == null || !studentId.equals(row.getStudentId())) {
            throw BizException.of(ErrorCode.WRONG_QUESTION_MISSING);
        }
        return row;
    }
}
