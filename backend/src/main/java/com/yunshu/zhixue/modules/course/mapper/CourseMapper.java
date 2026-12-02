package com.yunshu.zhixue.modules.course.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.yunshu.zhixue.modules.course.entity.Course;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.util.List;

/**
 * 课程 Mapper。bvid 唯一性含逻辑删除行（03 §6：已删除同名亦占用）；
 * 统计与删除前引用检查走单条 SQL。
 */
@Mapper
public interface CourseMapper extends BaseMapper<Course> {

    @Select("SELECT COUNT(*) FROM course WHERE bvid = #{bvid} " +
            "AND (#{excludeId} IS NULL OR id <> #{excludeId})")
    long countAnyByBvid(@Param("bvid") String bvid, @Param("excludeId") Long excludeId);

    /** 未删除课程总时长（分钟） */
    @Select("SELECT COALESCE(SUM(duration_minutes), 0) FROM course WHERE delete_flag = 0")
    long sumDurationMinutes();

    /** 关联学科数（主学科 + course_subject 额外学科去重；「其他学科」不计入，A-C01 口径） */
    @Select("SELECT COUNT(DISTINCT subject_id) FROM (" +
            "SELECT subject_id FROM course WHERE delete_flag = 0 AND subject_id IS NOT NULL " +
            "UNION " +
            "SELECT cs.subject_id FROM course_subject cs " +
            "INNER JOIN course c ON c.id = cs.course_id " +
            "WHERE cs.delete_flag = 0 AND c.delete_flag = 0" +
            ") t")
    long countRelatedSubjects();

    /** 被学习路线引用的路线数（删除前检查 A-C05：仅统计未删除路线与引用行） */
    @Select("SELECT COUNT(DISTINCT rc.route_id) FROM route_course rc " +
            "INNER JOIN learning_route lr ON lr.id = rc.route_id " +
            "WHERE rc.course_id = #{courseId} AND rc.delete_flag = 0 AND lr.delete_flag = 0")
    long countRoutesReferencing(@Param("courseId") Long courseId);

    /** 当前导入批次最大排序号（无导入批次时返回 NULL） */
    @Select("SELECT MAX(sort_order) FROM course WHERE sort_order IS NOT NULL")
    Integer maxImportSortOrder();

    /**
     * 课程列表分页（A-C02）。
     *
     * <p>排序：导入批次在前（sort_order 升序），非导入批次（sort_order IS NULL）排其后并保持最新在前（id 倒序）；
     * subjectId=0 → 主学科为空的「其他学科」；subjectId&gt;0 → 宽口径（主学科或 course_subject 关联）。
     */
    @Select("<script>" +
            "SELECT c.* FROM course c WHERE c.delete_flag = 0 " +
            "<if test='keyword != null'> AND c.name LIKE CONCAT('%', #{keyword}, '%')</if>" +
            "<if test='source != null'> AND c.source = #{source}</if>" +
            "<if test='subjectId == 0'> AND c.subject_id IS NULL " +
            " AND NOT EXISTS (SELECT 1 FROM course_subject cs WHERE cs.course_id = c.id AND cs.delete_flag = 0)</if>" +
            "<if test='subjectId != null and subjectId > 0'> AND (c.subject_id = #{subjectId} " +
            " OR EXISTS (SELECT 1 FROM course_subject cs WHERE cs.course_id = c.id AND cs.subject_id = #{subjectId} AND cs.delete_flag = 0))</if>" +
            " ORDER BY (c.sort_order IS NULL) ASC, c.sort_order ASC, c.id DESC" +
            "</script>")
    Page<Course> selectCoursePage(Page<Course> page,
                                  @Param("keyword") String keyword,
                                  @Param("subjectId") Long subjectId,
                                  @Param("source") Integer source);

    /** 按 bvid 查询课程（含逻辑删除行——唯一键不含 delete_flag，导入匹配需感知历史占用行） */
    @Select("SELECT * FROM course WHERE bvid = #{bvid} LIMIT 1")
    Course selectAnyByBvid(@Param("bvid") String bvid);

    /** 批量按 bvid 查询课程（含逻辑删除行，供导入匹配，避免 N+1） */
    @Select("<script>" +
            "SELECT * FROM course WHERE bvid IN " +
            "<foreach collection='bvids' item='b' open='(' separator=',' close=')'>#{b}</foreach>" +
            "</script>")
    List<Course> selectAnyByBvids(@Param("bvids") List<String> bvids);

    /** 批量按名称查询未删除课程（供导入按「name + source」匹配，避免 N+1） */
    @Select("<script>" +
            "SELECT * FROM course WHERE delete_flag = 0 AND name IN " +
            "<foreach collection='names' item='n' open='(' separator=',' close=')'>#{n}</foreach> " +
            "ORDER BY id ASC" +
            "</script>")
    List<Course> selectLiveByNames(@Param("names") List<String> names);

    /** 复活逻辑删除行（MP updateById 受逻辑删除过滤，无法触达已删除行） */
    @Update("UPDATE course SET delete_flag = 0 WHERE id = #{id}")
    int reviveById(@Param("id") Long id);

    /** 课程被学习路线引用明细（批量，供导入预览路线引用提示，避免 N+1） */
    @Select("<script>" +
            "SELECT DISTINCT rc.course_id AS courseId, rc.route_id AS routeId FROM route_course rc " +
            "INNER JOIN learning_route lr ON lr.id = rc.route_id " +
            "WHERE rc.course_id IN " +
            "<foreach collection='courseIds' item='cid' open='(' separator=',' close=')'>#{cid}</foreach> " +
            "AND rc.delete_flag = 0 AND lr.delete_flag = 0" +
            "</script>")
    List<CourseRouteRef> selectRouteRefsByCourseIds(@Param("courseIds") List<Long> courseIds);

    /** 路线引用明细 */
    record CourseRouteRef(Long courseId, Long routeId) {
    }
}
