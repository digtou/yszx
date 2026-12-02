package com.yunshu.zhixue.modules.course.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.yunshu.zhixue.modules.course.entity.CourseSubject;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.util.List;

/**
 * 课程-学科关联 Mapper。
 *
 * <p>差量对齐需感知已逻辑删除行（唯一键不含 delete_flag，重插同键会撞唯一约束），
 * 故提供不过滤 delete_flag 的查询（03 §4.4 口径，同 question_option）。
 */
@Mapper
public interface CourseSubjectMapper extends BaseMapper<CourseSubject> {

    /** 按课程查询关联行（含已逻辑删除行，按 id 升序保持插入顺序） */
    @Select("SELECT * FROM course_subject WHERE course_id = #{courseId} ORDER BY id ASC")
    List<CourseSubject> selectAnyByCourseId(@Param("courseId") Long courseId);

    /** 批量按课程查询关联行（含已逻辑删除行，供列表聚合，避免 N+1） */
    @Select("<script>" +
            "SELECT * FROM course_subject WHERE course_id IN " +
            "<foreach collection='courseIds' item='cid' open='(' separator=',' close=')'>#{cid}</foreach> " +
            "ORDER BY id ASC" +
            "</script>")
    List<CourseSubject> selectAnyByCourseIds(@Param("courseIds") List<Long> courseIds);

    /** 复活逻辑删除行（差量对齐重插同键会撞唯一约束，命中旧行时置回 delete_flag=0） */
    @Update("UPDATE course_subject SET delete_flag = 0 WHERE id = #{id}")
    int reviveById(@Param("id") Long id);
}
