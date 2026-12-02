package com.yunshu.zhixue.modules.route.dto;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

import java.util.List;

/**
 * 路线课程批量入参（04 A-R07 添加 / A-R09 重排）。
 * courseIds 非空、去重、每项 &gt; 0；A-R09 时为该路线当前课程的全量有序数组。
 */
public record RouteCoursesRequest(

        @NotEmpty(message = "请选择课程")
        List<@NotNull @Positive Long> courseIds
) {
}
