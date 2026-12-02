package com.yunshu.zhixue.modules.route.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.yunshu.zhixue.modules.route.entity.RouteCourseCompletion;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 学员课程完成记录 Mapper。
 *
 * <p>批量查询按学员 + 路线集合一次取回并 join 生效 route_course（04 §4.6 R7：避免 N+1；
 * 指向已逻辑删除 route_course 的孤儿完成记录天然排除，R10 口径）。
 */
@Mapper
public interface RouteCourseCompletionMapper extends BaseMapper<RouteCourseCompletion> {

    /** 学员在指定路线下已完成的路线课程（含归属信息，供进度与 lastCompletedAt 聚合） */
    @Select("<script>" +
            "SELECT rcc.route_course_id AS routeCourseId, rc.route_id AS routeId, " +
            "rc.course_id AS courseId, rcc.completed_at AS completedAt " +
            "FROM route_course_completion rcc " +
            "JOIN route_course rc ON rc.id = rcc.route_course_id AND rc.delete_flag = 0 " +
            "WHERE rcc.student_id = #{studentId} AND rcc.delete_flag = 0 " +
            "AND rc.route_id IN " +
            "<foreach collection='routeIds' item='rid' open='(' separator=',' close=')'>#{rid}</foreach>" +
            "</script>")
    List<CompletionRow> selectCompletionsByStudentAndRouteIds(@Param("studentId") Long studentId,
                                                              @Param("routeIds") List<Long> routeIds);

    /** 完成记录聚合行（route_course 归属信息 + 完成时间） */
    record CompletionRow(Long routeCourseId, Long routeId, Long courseId, LocalDateTime completedAt) {
    }
}
