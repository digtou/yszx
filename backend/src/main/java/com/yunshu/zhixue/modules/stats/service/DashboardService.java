package com.yunshu.zhixue.modules.stats.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.yunshu.zhixue.common.constant.AppConstants;
import com.yunshu.zhixue.common.constant.RedisKeys;
import com.yunshu.zhixue.common.exception.BizException;
import com.yunshu.zhixue.common.exception.ErrorCode;
import com.yunshu.zhixue.common.response.PageResult;
import com.yunshu.zhixue.common.util.TimeUtil;
import com.yunshu.zhixue.modules.stats.dto.ActivityRow;
import com.yunshu.zhixue.modules.stats.dto.AdminOverviewResponse;
import com.yunshu.zhixue.modules.stats.dto.QuestionDistributionResponse;
import com.yunshu.zhixue.modules.stats.dto.UserGrowthResponse;
import com.yunshu.zhixue.modules.stats.mapper.StatsMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * 管理端数据看板服务（04 §5.2 A-D01~A-D04，stats 只读口径）。
 *
 * <p>缓存策略（D22 / 02 §2.5）：指标与趋势（overview / user-growth / 分布）读写
 * Redis 5 分钟短缓存；最近活动强实时、不缓存。趋势口径（已确认）：
 * 统计卡趋势 = 近 7 天新增量（上海日界 [今天-6, 今天]）。
 */
@Service
@RequiredArgsConstructor
public class DashboardService {

    private static final ZoneId SHANGHAI = ZoneId.of(AppConstants.ZONE_ASIA_SHANGHAI);
    private static final Duration CACHE_TTL = Duration.ofMinutes(5);
    /** A-D02 仅接受的区间档位 */
    private static final List<Integer> GROWTH_RANGES = List.of(7, 30, 90);

    private final StatsMapper statsMapper;
    private final StringRedisTemplate redisTemplate;
    private final ObjectMapper objectMapper;

    /** A-D01 统计卡 4 项 + 近 7 天趋势（缓存 5 分钟） */
    public AdminOverviewResponse overview() {
        String key = RedisKeys.DASHBOARD_CACHE + "overview";
        AdminOverviewResponse cached = readCache(key, AdminOverviewResponse.class);
        if (cached != null) {
            return cached;
        }
        LocalDate startDay = LocalDate.now(SHANGHAI).minusDays(6);
        StatsMapper.AdminOverviewRow row = statsMapper.overview(startDay);
        AdminOverviewResponse response = new AdminOverviewResponse(
                row.subjectCount(), row.subjectTrend(),
                row.questionCount(), row.questionTrend(),
                row.userCount(), row.userTrend(),
                row.interviewCount(), row.interviewTrend());
        writeCache(key, response);
        return response;
    }

    /** A-D02 用户增长曲线（日粒度，range 仅 7/30/90；缺日补 0；缓存 5 分钟） */
    public UserGrowthResponse userGrowth(int range) {
        if (!GROWTH_RANGES.contains(range)) {
            throw BizException.of(ErrorCode.PARAM_INVALID, "range 仅支持 7、30、90");
        }
        String key = RedisKeys.DASHBOARD_CACHE + "user-growth:" + range;
        UserGrowthResponse cached = readCache(key, UserGrowthResponse.class);
        if (cached != null) {
            return cached;
        }

        LocalDate today = LocalDate.now(SHANGHAI);
        LocalDate startDay = today.minusDays(range - 1L);
        Map<LocalDate, Long> counts = statsMapper.userGrowth(TimeUtil.dayStartUtc(startDay))
                .stream()
                .collect(Collectors.toMap(StatsMapper.DayCountRow::day,
                        StatsMapper.DayCountRow::cnt, Long::sum));

        List<UserGrowthResponse.Point> points = new ArrayList<>(range);
        for (LocalDate day = startDay; !day.isAfter(today); day = day.plusDays(1)) {
            points.add(new UserGrowthResponse.Point(day.toString(),
                    counts.getOrDefault(day, 0L)));
        }
        UserGrowthResponse response = new UserGrowthResponse(range, points);
        writeCache(key, response);
        return response;
    }

    /** A-D03 题目学科分布（不分页白名单；缓存 5 分钟） */
    public QuestionDistributionResponse questionDistribution() {
        String key = RedisKeys.DASHBOARD_CACHE + "question-distribution";
        QuestionDistributionResponse cached = readCache(key, QuestionDistributionResponse.class);
        if (cached != null) {
            return cached;
        }
        List<QuestionDistributionResponse.Item> items = statsMapper.questionDistribution()
                .stream()
                .map(r -> new QuestionDistributionResponse.Item(
                        r.subjectId(), r.subjectName(), r.cnt()))
                .toList();
        QuestionDistributionResponse response = new QuestionDistributionResponse(items);
        writeCache(key, response);
        return response;
    }

    /** A-D04 最近活动（operation_log 最新在前，不缓存） */
    public PageResult<ActivityRow> recentActivities(Long page, Long pageSize) {
        long safePage = page == null || page < 1 ? AppConstants.DEFAULT_PAGE : page;
        long safeSize = pageSize == null || pageSize < 1 ? AppConstants.DEFAULT_PAGE_SIZE
                : Math.min(pageSize, AppConstants.MAX_PAGE_SIZE);
        long total = statsMapper.countActivities();
        List<ActivityRow> rows = statsMapper.recentActivities(
                        (int) safeSize, (safePage - 1) * safeSize)
                .stream()
                .map(r -> new ActivityRow(r.id(), r.username(), r.action(),
                        r.targetType(), r.targetName(),
                        TimeUtil.toDisplay(r.createdAt())))
                .toList();
        return PageResult.of(rows, total, safePage, safeSize);
    }

    // ---------- 缓存读写（JSON 字符串，TTL 5 分钟） ----------

    private <T> T readCache(String key, Class<T> type) {
        String json = redisTemplate.opsForValue().get(key);
        if (json == null) {
            return null;
        }
        try {
            return objectMapper.readValue(json, type);
        } catch (JsonProcessingException e) {
            // 缓存脏数据：忽略并回源重建
            redisTemplate.delete(key);
            return null;
        }
    }

    private void writeCache(String key, Object value) {
        try {
            redisTemplate.opsForValue().set(key, objectMapper.writeValueAsString(value), CACHE_TTL);
        } catch (JsonProcessingException e) {
            // 序列化失败不阻断响应，仅失去缓存
        }
    }
}
