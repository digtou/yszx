package com.yunshu.zhixue.modules.interview.service;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.yunshu.zhixue.common.exception.BizException;
import com.yunshu.zhixue.common.exception.ErrorCode;
import com.yunshu.zhixue.common.response.PageResult;
import com.yunshu.zhixue.common.util.TimeUtil;
import com.yunshu.zhixue.modules.ai.dto.InterviewReportDraft;
import com.yunshu.zhixue.modules.ai.service.InterviewAiService;
import com.yunshu.zhixue.modules.interview.dto.InterviewRecordItem;
import com.yunshu.zhixue.modules.interview.dto.InterviewReportResponse;
import com.yunshu.zhixue.modules.interview.dto.InterviewStatsResponse;
import com.yunshu.zhixue.modules.interview.entity.InterviewRecord;
import com.yunshu.zhixue.modules.interview.entity.InterviewReport;
import com.yunshu.zhixue.modules.interview.mapper.InterviewQuestionScoreMapper;
import com.yunshu.zhixue.modules.interview.mapper.InterviewRecordMapper;
import com.yunshu.zhixue.modules.interview.mapper.InterviewReportMapper;
import com.yunshu.zhixue.modules.subject.dto.SubjectDictItem;
import com.yunshu.zhixue.modules.subject.service.SubjectService;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * 面试报告与记录（04 §4.7 P-I05 详情 / P-I06 重新生成 / P-I07 记录 / P-I08 统计）。
 *
 * <p>报告各列存 ai 层草稿的 JSON 序列化文本；读侧解析为响应结构。
 * 重新生成基于既有逐题得分重新调用 AI 并覆盖原报告（单事务更新）。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class InterviewReportService {

    private static final List<String> DIFFICULTY_LABELS = List.of("", "简单", "中等", "困难");

    private final InterviewRecordMapper recordMapper;
    private final InterviewQuestionScoreMapper scoreMapper;
    private final InterviewReportMapper reportMapper;
    private final SubjectService subjectService;
    private final InterviewAiService interviewAiService;
    private final ObjectMapper objectMapper = new ObjectMapper();

    // ---------- P-I05 报告详情 ----------

    /** 报告详情：本人记录 + 报告行 + 逐题回放 + 趋势（无上一条为 null）+ AI 覆盖率 */
    public InterviewReportResponse detail(Long studentId, Long reportId) {
        InterviewReport report = reportMapper.selectById(reportId);
        if (report == null) {
            throw BizException.of(ErrorCode.NOT_FOUND, "面试报告不存在");
        }
        InterviewRecord record = recordMapper.selectById(report.getInterviewRecordId());
        if (record == null || !studentId.equals(record.getStudentId())) {
            throw BizException.of(ErrorCode.NOT_FOUND, "面试报告不存在");
        }
        return buildResponse(studentId, record, report);
    }

    // ---------- P-I06 重新生成报告 ----------

    /** 基于本次逐题得分重新调用 AI 生成报告，覆盖原报告（单事务）；AI 失败 20010 不落库 */
    public InterviewReportResponse regenerate(Long studentId, Long reportId) {
        InterviewReport existing = reportMapper.selectById(reportId);
        if (existing == null) {
            throw BizException.of(ErrorCode.NOT_FOUND, "面试报告不存在");
        }
        InterviewRecord record = recordMapper.selectById(existing.getInterviewRecordId());
        if (record == null || !studentId.equals(record.getStudentId())) {
            throw BizException.of(ErrorCode.NOT_FOUND, "面试报告不存在");
        }
        InterviewReportDraft draft = generateDraft(record);
        InterviewReport updated = applyDraft(existing, draft);
        reportMapper.updateById(updated);
        return buildResponse(studentId, record, updated);
    }

    /** AI 报告草稿生成；失败转 20010（04 §4.7 P-I04/P-I06，不落库可重试） */
    InterviewReportDraft generateDraft(InterviewRecord record) {
        List<InterviewQuestionScoreMapper.ScoreRow> scores =
                scoreMapper.selectByRecordId(record.getId());
        String subjectName = subjectName(record.getSubjectId());
        List<InterviewAiService.QuestionReview> reviews = scores.stream()
                .map(s -> new InterviewAiService.QuestionReview(
                        s.questionText(),
                        s.studentAnswer(),
                        s.score() == null ? 0 : s.score().intValue(),
                        s.aiFeedback() == null ? "" : s.aiFeedback()))
                .toList();
        try {
            return interviewAiService.generateReport(new InterviewAiService.ReportContext(
                    subjectName, difficultyLabel(record.getDifficulty()),
                    record.getOverallScore() == null ? BigDecimal.ZERO : record.getOverallScore(),
                    reviews, null));
        } catch (Exception e) {
            log.warn("AI 报告生成失败: {}", e.getMessage());
            throw BizException.of(ErrorCode.AI_SERVICE_UNAVAILABLE);
        }
    }

    /** 草稿 → 报告行 JSON 列（finish 与 regenerate 共用） */
    InterviewReport applyDraft(InterviewReport report, InterviewReportDraft draft) {
        report.setRadarJson(writeJson(draft.dimensions()));
        report.setStrengths(writeJson(draft.strengths()));
        report.setWeaknesses(writeJson(draft.weaknesses()));
        report.setSuggestions(writeJson(draft.suggestions()));
        report.setImprovementCardsJson(writeJson(draft.improveCards()));
        return report;
    }

    // ---------- P-I07 记录列表 ----------

    /** 记录分页（完成时间倒序；无记录返回空页） */
    public PageResult<InterviewRecordItem> records(Long studentId, Long page, Long pageSize) {
        long safePage = page == null || page < 1 ? 1 : page;
        long safeSize = pageSize == null || pageSize < 1 ? 10 : Math.min(pageSize, 100);
        com.baomidou.mybatisplus.core.metadata.IPage<InterviewRecordMapper.RecordRow> result =
                recordMapper.selectRecordPage(new Page<>(safePage, safeSize), studentId);
        List<InterviewRecordItem> items = result.getRecords().stream()
                .map(row -> new InterviewRecordItem(
                        row.recordId(), row.subjectId(), row.subjectName(), row.difficulty(),
                        row.questionCount(), row.overallScore(), row.totalDuration(),
                        formatDisplay(row.completedAt()), row.reportId(),
                        row.reportId() != null))
                .toList();
        return PageResult.of(items, result.getTotal(), safePage, safeSize);
    }

    // ---------- P-I08 面试统计 ----------

    /** 记录页四张统计卡（总次数 / 平均分 / 最高分 / 累计秒数） */
    public InterviewStatsResponse stats(Long studentId) {
        InterviewRecordMapper.StatsRow row = recordMapper.selectStats(studentId);
        if (row == null || row.total() == 0) {
            return new InterviewStatsResponse(0, BigDecimal.ZERO, BigDecimal.ZERO, 0L);
        }
        return new InterviewStatsResponse(
                row.total(),
                scale1(row.avgScore()),
                scale1(row.maxScore()),
                row.totalDuration() == null ? 0L : row.totalDuration());
    }

    // ---------- 内部 ----------

    private InterviewReportResponse buildResponse(Long studentId, InterviewRecord record,
                                                  InterviewReport report) {
        List<InterviewQuestionScoreMapper.ScoreRow> scores =
                scoreMapper.selectByRecordId(record.getId());

        // 趋势：时间上一条已完成面试（不限学科，Q5 定稿）；无上一条为 null
        BigDecimal trendDelta = null;
        if (record.getOverallScore() != null && record.getCompletedAt() != null) {
            BigDecimal previous = recordMapper.selectPreviousScore(
                    studentId, record.getCompletedAt());
            if (previous != null) {
                trendDelta = record.getOverallScore().subtract(previous).setScale(1, RoundingMode.HALF_UP);
            }
        }

        // AI 覆盖率 = 快照题（question_id 为空）占比
        double aiCoverage = scores.isEmpty() ? 0
                : scores.stream().filter(s -> s.questionId() == null).count()
                * 1.0 / scores.size();

        int answeredCount = (int) scores.stream()
                .filter(s -> s.studentAnswer() != null && !s.studentAnswer().isBlank())
                .count();

        List<InterviewReportResponse.QuestionReview> reviews = scores.stream()
                .map(s -> new InterviewReportResponse.QuestionReview(
                        s.questionOrder(), s.questionText(), s.studentAnswer(),
                        s.score(), s.aiFeedback()))
                .toList();

        return new InterviewReportResponse(
                scale1(record.getOverallScore()),
                trendDelta == null ? null : scale1(trendDelta),
                parseArray(report.getRadarJson(),
                        new TypeReference<List<InterviewReportResponse.Dimension>>() {
                        }),
                parseArray(report.getStrengths(),
                        new TypeReference<List<String>>() {
                        }),
                parseArray(report.getWeaknesses(),
                        new TypeReference<List<InterviewReportResponse.Weakness>>() {
                        }),
                parseArray(report.getSuggestions(),
                        new TypeReference<List<String>>() {
                        }),
                parseArray(report.getImprovementCardsJson(),
                        new TypeReference<List<InterviewReportResponse.Card>>() {
                        }),
                reviews,
                Math.round(aiCoverage * 100.0) / 100.0,
                record.getId(),
                record.getSubjectId(),
                subjectName(record.getSubjectId()),
                record.getDifficulty(),
                record.getQuestionCount(),
                answeredCount,
                record.getTotalDuration(),
                formatDisplay(record.getCompletedAt()));
    }

    private <T> List<T> parseArray(String json, TypeReference<List<T>> type) {
        if (json == null || json.isBlank()) {
            return List.of();
        }
        try {
            List<T> items = objectMapper.readValue(json, type);
            return items == null ? List.of() : items;
        } catch (Exception e) {
            log.warn("报告 JSON 解析失败: {}", e.getMessage());
            return List.of();
        }
    }

    private String writeJson(Object value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (Exception e) {
            throw new IllegalStateException("报告序列化失败", e);
        }
    }

    private String subjectName(Long subjectId) {
        Map<Long, String> names = subjectService.listDict().stream()
                .collect(Collectors.toMap(SubjectDictItem::id, SubjectDictItem::name, (a, b) -> a));
        return names.getOrDefault(subjectId, "");
    }

    /** 难度枚举 → 文案（1 简单 / 2 中等 / 3 困难） */
    static String difficultyLabel(Integer difficulty) {
        int value = difficulty == null ? 2 : difficulty;
        return value >= 1 && value <= 3 ? DIFFICULTY_LABELS.get(value) : "中等";
    }

    private static BigDecimal scale1(BigDecimal value) {
        return value == null ? BigDecimal.ZERO : value.setScale(1, RoundingMode.HALF_UP);
    }

    /** UTC 存储 → 展示（+8h，04 §2.11） */
    private static String formatDisplay(java.time.LocalDateTime utc) {
        java.time.LocalDateTime display = TimeUtil.toDisplay(utc);
        return display == null ? null : display.toString();
    }
}
