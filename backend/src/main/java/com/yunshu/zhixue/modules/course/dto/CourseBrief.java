package com.yunshu.zhixue.modules.course.dto;

/**
 * 课程简要信息（id/名称/BV号/时长/来源/封面）：供学习路线模块经 Service 接口取数
 * （02 §3.2 不跨模块直连 Mapper）。source/coverUrl 为学员端 P-R02 课程行所需。
 */
public record CourseBrief(
        Long id,
        String name,
        String bvid,
        Integer durationMinutes,
        Integer source,
        String coverUrl
) {
}
