package com.yunshu.zhixue.common.response;

import java.util.List;

/**
 * 统一分页结果（04 §2.4）。
 *
 * <p>page 从 1 起、默认 10、上限 100。
 *
 * @param <T> 行数据类型
 */
public record PageResult<T>(List<T> list, long total, long page, long pageSize) {

    public static <T> PageResult<T> of(List<T> list, long total, long page, long pageSize) {
        return new PageResult<>(list, total, page, pageSize);
    }
}