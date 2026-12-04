package com.yunshu.zhixue.modules.stats.dto;

import java.util.List;

/**
 * 用户增长曲线（04 §5.2 A-D02）：日粒度新增注册学员，缺日子补 0。
 *
 * @param range  实际生效的区间（7/30/90）
 * @param points 按日期升序的点列，date 为上海自然日 yyyy-MM-dd
 */
public record UserGrowthResponse(
        int range,
        List<Point> points
) {

    /** 单日新增点 */
    public record Point(String date, long count) {
    }
}
