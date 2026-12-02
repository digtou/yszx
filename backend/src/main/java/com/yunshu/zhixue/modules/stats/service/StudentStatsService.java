package com.yunshu.zhixue.modules.stats.service;

import com.yunshu.zhixue.common.constant.AppConstants;
import com.yunshu.zhixue.common.response.PageResult;
import com.yunshu.zhixue.common.util.TimeUtil;
import com.yunshu.zhixue.modules.stats.dto.InterviewRecordRow;
import com.yunshu.zhixue.modules.stats.dto.StudentStats;
import com.yunshu.zhixue.modules.stats.mapper.StatsMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;

/**
 * 学员学习统计服务（04 A-U01/A-U06/A-U07，stats 只读口径）。
 *
 * <p>批量聚合按学员 id 一次 GROUP BY 取回（避免 N+1，注 2）；无数据学员补 0。
 * 统计只计入未删除明细行，不用演示数据填充。
 */
@Service
@RequiredArgsConstructor
public class StudentStatsService {

    private final StatsMapper statsMapper;

    /**
     * 批量学员统计（studyDays/practiceCount/accuracyRate/courseCount/interviewCount）。
     * 对入参中每个学员都返回条目——无明细的补全零统计。
     */
    public Map<Long, StudentStats> batchStats(Collection<Long> studentIds) {
        Map<Long, StudentStats> result = new LinkedHashMap<>();
        LinkedHashSet<Long> uniqueIds = new LinkedHashSet<>(studentIds);
        if (uniqueIds.isEmpty()) {
            return result;
        }
        for (Long id : uniqueIds) {
            result.put(id, StudentStats.zero(id));
        }

        Map<Long, StatsMapper.PracticeStatRow> practiceById = new LinkedHashMap<>();
        for (StatsMapper.PracticeStatRow row : statsMapper.practiceStats(uniqueIds)) {
            practiceById.put(row.studentId(), row);
        }
        Map<Long, Long> interviewById = new LinkedHashMap<>();
        for (StatsMapper.CountRow row : statsMapper.interviewCounts(uniqueIds)) {
            interviewById.put(row.studentId(), row.cnt());
        }
        Map<Long, Long> courseById = new LinkedHashMap<>();
        for (StatsMapper.CountRow row : statsMapper.courseCounts(uniqueIds)) {
            courseById.put(row.studentId(), row.cnt());
        }

        for (Long id : uniqueIds) {
            StatsMapper.PracticeStatRow practice = practiceById.get(id);
            long practiceCount = practice == null ? 0 : practice.practiceCount();
            long correctCount = practice == null ? 0 : practice.correctCount();
            long studyDays = practice == null ? 0 : practice.studyDays();
            int accuracyRate = practiceCount == 0 ? 0
                    : (int) Math.round(correctCount * 100.0 / practiceCount);
            result.put(id, new StudentStats(
                    id,
                    studyDays,
                    practiceCount,
                    accuracyRate,
                    courseById.getOrDefault(id, 0L),
                    interviewById.getOrDefault(id, 0L)));
        }
        return result;
    }

    /** 单学员统计（A-U06 详情） */
    public StudentStats stats(Long studentId) {
        return batchStats(List.of(studentId)).getOrDefault(studentId, StudentStats.zero(studentId));
    }

    /** 错题本题数（P-M01 wrongQuestionCount，未删除行） */
    public long wrongQuestionCount(Long studentId) {
        return statsMapper.wrongQuestionCount(studentId);
    }

    /**
     * 该学员 AI 面试记录分页（A-U07，默认 5 条/页、上限 100）。
     * completedAt 出参转 Asia/Shanghai 展示值（04 §2.11）。
     */
    public PageResult<InterviewRecordRow> pageInterviewRecords(Long studentId, Long page, Long pageSize) {
        long safePage = page == null || page < 1 ? AppConstants.DEFAULT_PAGE : page;
        long safeSize = pageSize == null || pageSize < 1 ? 5L : Math.min(pageSize, AppConstants.MAX_PAGE_SIZE);
        long total = statsMapper.countInterviewRecords(studentId);
        if (total == 0) {
            return PageResult.of(List.of(), 0, safePage, safeSize);
        }
        long offset = (safePage - 1) * safeSize;
        List<InterviewRecordRow> rows = statsMapper
                .pageInterviewRecords(studentId, (int) safeSize, offset).stream()
                .map(r -> new InterviewRecordRow(
                        r.id(),
                        TimeUtil.toDisplay(r.completedAt()),
                        r.subjectName(),
                        r.difficulty(),
                        r.questionCount(),
                        r.overallScore()))
                .toList();
        return PageResult.of(rows, total, safePage, safeSize);
    }
}
