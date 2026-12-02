package com.yunshu.zhixue.modules.stats.service;

import com.yunshu.zhixue.common.constant.AppConstants;
import com.yunshu.zhixue.common.util.TimeUtil;
import com.yunshu.zhixue.modules.stats.dto.HotStageItem;
import com.yunshu.zhixue.modules.stats.dto.LearningOverviewResponse;
import com.yunshu.zhixue.modules.stats.dto.PlatformStatsResponse;
import com.yunshu.zhixue.modules.stats.mapper.StatsMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 学员端首页统计服务（04 §4.2 P-H01~P-H03，stats 只读口径）。
 *
 * <p>P-H01/P-H02 公开；P-H03 需登录，由调用方（controller）取当前学员 id。
 * 时间一律按 Asia/Shanghai 日界换算（D17），无数据如实返回 0。
 */
@Service
@RequiredArgsConstructor
public class HomeStatsService {

    private static final ZoneId SHANGHAI = ZoneId.of(AppConstants.ZONE_ASIA_SHANGHAI);

    private final StatsMapper statsMapper;

    /** P-H01 平台数据（公开）：学员数/已上架面试题数/面试数/好评率 */
    public PlatformStatsResponse platformStats() {
        StatsMapper.PlatformStatsRow row = statsMapper.platformStats();
        int goodRate = row.interviewCount() == 0 ? 0
                : (int) Math.round(row.goodCount() * 100.0 / row.interviewCount());
        return new PlatformStatsResponse(
                row.studentCount(), row.questionCount(), row.interviewCount(), goodRate);
    }

    /** P-H02 热门阶段（公开）：按已上架题目数倒序返回全部启用阶段 */
    public List<HotStageItem> hotStages() {
        return statsMapper.hotStages().stream()
                .map(r -> new HotStageItem(r.stageId(), r.subjectId(), r.subjectName(),
                        r.stageName(), r.questionCount()))
                .toList();
    }

    /** P-H03 学习概览（登录）：连续天数/正确率/总练习数 + 近 7 天趋势 + 今日练习 + 引导标记 */
    public LearningOverviewResponse learningOverview(Long studentId) {
        LocalDate today = LocalDate.now(SHANGHAI);
        LocalDateTime weekStartUtc = TimeUtil.dayStartUtc(today.minusDays(6));

        // 正确率与总练习数（复用批量刷题统计口径）
        StatsMapper.PracticeStatRow practice = statsMapper
                .practiceStats(List.of(studentId)).stream().findFirst().orElse(null);
        long totalPracticeCount = practice == null ? 0 : practice.practiceCount();
        int accuracyRate = totalPracticeCount == 0 ? 0
                : (int) Math.round(practice.correctCount() * 100.0 / totalPracticeCount);

        // 近 7 天趋势：补零后按日期升序
        Map<LocalDate, Long> trendMap = statsMapper.weekTrend(studentId, weekStartUtc).stream()
                .collect(Collectors.toMap(StatsMapper.DayCountRow::day,
                        StatsMapper.DayCountRow::cnt, (a, b) -> a));
        List<LearningOverviewResponse.WeekTrendItem> weekTrend = new ArrayList<>();
        for (int i = 6; i >= 0; i--) {
            LocalDate date = today.minusDays(i);
            weekTrend.add(new LearningOverviewResponse.WeekTrendItem(
                    date.toString(), trendMap.getOrDefault(date, 0L)));
        }
        int todayCount = Math.toIntExact(trendMap.getOrDefault(today, 0L));

        // 连续学习天数：从今天起回数；今日未练但昨日有练时计至昨日（当天未结束不算中断）
        Set<LocalDate> practiceDays = statsMapper.practiceDays(studentId).stream()
                .map(StatsMapper.DayRow::day)
                .collect(Collectors.toCollection(HashSet::new));
        long consecutiveDays = 0;
        LocalDate cursor = today;
        if (!practiceDays.contains(cursor) && practiceDays.contains(cursor.minusDays(1))) {
            cursor = cursor.minusDays(1);
        }
        while (practiceDays.contains(cursor)) {
            consecutiveDays++;
            cursor = cursor.minusDays(1);
        }

        Integer guideFlag = statsMapper.guideFinished(studentId);
        return new LearningOverviewResponse(
                new LearningOverviewResponse.LearningStats(
                        consecutiveDays, accuracyRate, totalPracticeCount),
                weekTrend,
                todayCount,
                guideFlag != null && guideFlag == 1);
    }
}
