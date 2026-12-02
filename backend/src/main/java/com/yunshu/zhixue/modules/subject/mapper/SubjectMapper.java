package com.yunshu.zhixue.modules.subject.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.yunshu.zhixue.modules.subject.entity.Subject;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

/**
 * 学科 Mapper。名称唯一性含逻辑删除行（03 §6：已删除同名亦占用）；
 * 卡片计数走批量分组 SQL 一次取回（避免 N+1），关联计数供删除前检查（A-S06）。
 */
@Mapper
public interface SubjectMapper extends BaseMapper<Subject> {

    @Select("SELECT COUNT(*) FROM subject WHERE name = #{name} " +
            "AND (#{excludeId} IS NULL OR id <> #{excludeId})")
    long countAnyByName(@Param("name") String name, @Param("excludeId") Long excludeId);

    /** 各学科关联课程数：主学科 + course_subject 额外学科去重计数（「其他学科」不计入，04 §5.3 口径） */
    @Select("SELECT subject_id AS subjectId, COUNT(*) AS cnt FROM (" +
            "SELECT id AS course_id, subject_id FROM course WHERE delete_flag = 0 AND subject_id IS NOT NULL " +
            "UNION " +
            "SELECT cs.course_id, cs.subject_id FROM course_subject cs " +
            "INNER JOIN course c ON c.id = cs.course_id " +
            "WHERE cs.delete_flag = 0 AND c.delete_flag = 0" +
            ") t GROUP BY subject_id")
    List<SubjectCount> countCoursesGroupBySubject();

    /** 各学科学习路线数 */
    @Select("SELECT subject_id AS subjectId, COUNT(*) AS cnt FROM learning_route " +
            "WHERE delete_flag = 0 GROUP BY subject_id")
    List<SubjectCount> countRoutesGroupBySubject();

    /** 各学科题目数（未删除题目，含禁用/下架/草稿） */
    @Select("SELECT s.subject_id AS subjectId, COUNT(*) AS cnt FROM question q " +
            "INNER JOIN stage s ON s.id = q.stage_id " +
            "WHERE q.delete_flag = 0 GROUP BY s.subject_id")
    List<SubjectCount> countQuestionsGroupBySubject();

    // ---------- 删除前关联检查（A-S06） ----------

    @Select("SELECT COUNT(*) FROM stage WHERE subject_id = #{subjectId} AND delete_flag = 0")
    long countStagesBySubject(@Param("subjectId") Long subjectId);

    @Select("SELECT COUNT(*) FROM question q INNER JOIN stage s ON s.id = q.stage_id " +
            "WHERE s.subject_id = #{subjectId} AND q.delete_flag = 0")
    long countQuestionsBySubject(@Param("subjectId") Long subjectId);

    @Select("SELECT COUNT(*) FROM (" +
            "SELECT id AS course_id, subject_id FROM course WHERE delete_flag = 0 AND subject_id IS NOT NULL " +
            "UNION " +
            "SELECT cs.course_id, cs.subject_id FROM course_subject cs " +
            "INNER JOIN course c ON c.id = cs.course_id " +
            "WHERE cs.delete_flag = 0 AND c.delete_flag = 0" +
            ") t WHERE t.subject_id = #{subjectId}")
    long countCoursesBySubject(@Param("subjectId") Long subjectId);

    @Select("SELECT COUNT(*) FROM learning_route WHERE subject_id = #{subjectId} AND delete_flag = 0")
    long countRoutesBySubject(@Param("subjectId") Long subjectId);

    // ---------- 统计卡（A-S01，宽口径仅排除逻辑删除） ----------

    @Select("SELECT COUNT(DISTINCT s.subject_id) FROM stage s " +
            "INNER JOIN subject sub ON sub.id = s.subject_id " +
            "WHERE s.delete_flag = 0 AND sub.delete_flag = 0")
    long countSubjectsWithStage();

    @Select("SELECT COUNT(*) FROM question WHERE delete_flag = 0")
    long countAllQuestions();

    /** 分组计数结果 */
    record SubjectCount(Long subjectId, long cnt) {
    }
}
