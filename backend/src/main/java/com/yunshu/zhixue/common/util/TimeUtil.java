package com.yunshu.zhixue.common.util;

import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * 时区转换工具（04 §2.11）：存储统一 UTC，接口进出按 Asia/Shanghai（+08:00）展示。
 */
public final class TimeUtil {

    /** 展示偏移：UTC → 东八区 */
    private static final long SHANGHAI_OFFSET_HOURS = 8L;

    private TimeUtil() {
    }

    /** UTC 存储值 → 展示值（+08:00） */
    public static LocalDateTime toDisplay(LocalDateTime utc) {
        return utc == null ? null : utc.plusHours(SHANGHAI_OFFSET_HOURS);
    }

    /** 展示日期（上海自然日）→ UTC 起点，用于范围查询下界 */
    public static LocalDateTime dayStartUtc(LocalDate shanghaiDate) {
        return shanghaiDate.atStartOfDay().minusHours(SHANGHAI_OFFSET_HOURS);
    }

    /** 展示日期（上海自然日）→ UTC 次日起点，用于范围查询上界（不含） */
    public static LocalDateTime dayEndUtcExclusive(LocalDate shanghaiDate) {
        return shanghaiDate.plusDays(1).atStartOfDay().minusHours(SHANGHAI_OFFSET_HOURS);
    }
}
