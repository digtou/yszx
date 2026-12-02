package com.yunshu.zhixue.modules.student.dto;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;

import java.util.List;

/**
 * 学员批量删除入参（04 A-U05）。
 *
 * @param ids 学员 id 列表（非空、去重、每项 >0、最多 100 个，服务端去重校验）
 */
public record BatchIdsRequest(

        @NotEmpty(message = "学员 id 不能为空")
        @Size(max = 100, message = "单次最多 100 个学员")
        List<Long> ids
) {
}
