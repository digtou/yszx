package com.yunshu.zhixue.modules.route.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.yunshu.zhixue.modules.route.entity.RouteCourse;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.util.List;

/**
 * 路线-课程关联 Mapper。
 *
 * <p>移除为逻辑删除、重新添加复活旧行（唯一键不含 delete_flag，口径同 course_subject）；
 * 删除路线时级联翻转本表（D4-12⑤：保留行）。
 */
@Mapper
public interface RouteCourseMapper extends BaseMapper<RouteCourse> {

    /** 路线的生效关联行（按学习顺序：sort_order 升序、course_id 升序兜底） */
    @Select("SELECT * FROM route_course WHERE route_id = #{routeId} AND delete_flag = 0 " +
            "ORDER BY sort_order ASC, course_id ASC")
    List<RouteCourse> selectActiveByRouteId(@Param("routeId") Long routeId);

    /** 批量取生效关联行（供卡片列表聚合，避免 N+1） */
    @Select("<script>" +
            "SELECT * FROM route_course WHERE delete_flag = 0 AND route_id IN " +
            "<foreach collection='routeIds' item='rid' open='(' separator=',' close=')'>#{rid}</foreach> " +
            "ORDER BY route_id ASC, sort_order ASC, course_id ASC" +
            "</script>")
    List<RouteCourse> selectActiveByRouteIds(@Param("routeIds") List<Long> routeIds);

    /** 路线的全部关联行（含已逻辑删除行，复活场景需感知） */
    @Select("SELECT * FROM route_course WHERE route_id = #{routeId} ORDER BY id ASC")
    List<RouteCourse> selectAnyByRouteId(@Param("routeId") Long routeId);

    /** 当前最大学习顺序（无生效行返回 0） */
    @Select("SELECT COALESCE(MAX(sort_order), 0) FROM route_course " +
            "WHERE route_id = #{routeId} AND delete_flag = 0")
    int maxActiveSortOrder(@Param("routeId") Long routeId);

    /** 复活逻辑删除行（重新添加曾移除的课程，避免撞唯一键） */
    @Update("UPDATE route_course SET delete_flag = 0, sort_order = #{sortOrder} WHERE id = #{id}")
    int reviveById(@Param("id") Long id, @Param("sortOrder") int sortOrder);

    /** 重写学习顺序 */
    @Update("UPDATE route_course SET sort_order = #{sortOrder} WHERE id = #{id}")
    int updateSortOrder(@Param("id") Long id, @Param("sortOrder") int sortOrder);

    /** 删除路线时级联逻辑删除关联行（D4-12⑤：保留行、翻转 delete_flag） */
    @Update("UPDATE route_course SET delete_flag = 1 WHERE route_id = #{routeId} AND delete_flag = 0")
    int cascadeDeleteByRouteId(@Param("routeId") Long routeId);
}
