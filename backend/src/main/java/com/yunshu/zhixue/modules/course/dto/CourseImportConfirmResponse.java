package com.yunshu.zhixue.modules.course.dto;

/**
 * 课程导入确认结果（04 A-C07）：同一文件内 BV 号重复时后行覆盖前行，仅入库一条。
 */
public record CourseImportConfirmResponse(
        int createCount,
        int updateCount,
        int totalCount
) {
}
