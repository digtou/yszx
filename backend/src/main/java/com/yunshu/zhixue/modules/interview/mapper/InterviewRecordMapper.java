package com.yunshu.zhixue.modules.interview.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.yunshu.zhixue.modules.interview.entity.InterviewRecord;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 面试记录 Mapper（P-I07 列表 / P-I08 统计 / P-I05 趋势对比，跨表 join subject 经本模块自定义 SQL）。
 */
@Mapper
public interface InterviewRecordMapper extends BaseMapper<InterviewRecord> {

    /** P-I07 记录分页行（join 学科名 + 关联报告 id；reportId 为 null = 无报告） */
    @Select("SELECT r.id AS recordId, r.subject_id AS subjectId, s.name AS subjectName, "
            + "r.difficulty AS difficulty, r.question_count AS questionCount, "
            + "r.overall_score AS overallScore, r.total_duration AS totalDuration, "
            + "r.completed_at AS completedAt, "
            + "(SELECT ir.id FROM interview_report ir "
            + "WHERE ir.interview_record_id = r.id AND ir.delete_flag = 0 LIMIT 1) AS reportId "
            + "FROM interview_record r "
            + "JOIN subject s ON s.id = r.subject_id AND s.delete_flag = 0 "
            + "WHERE r.student_id = #{studentId} AND r.delete_flag = 0 "
            + "ORDER BY r.completed_at DESC, r.id DESC")
    IPage<RecordRow> selectRecordPage(Page<RecordRow> page, @Param("studentId") Long studentId);

    /** P-I07 行（completedAt 为 UTC 存储值，出参转展示时区；reportId null = 无报告） */
    record RecordRow(Long recordId, Long subjectId, String subjectName, Integer difficulty,
                     Integer questionCount, BigDecimal overallScore, Integer totalDuration,
                     LocalDateTime completedAt, Long reportId) {
    }

    /** P-I08 面试统计（总次数 / 平均分 / 最高分 / 累计秒数） */
    @Select("SELECT COUNT(*) AS total, AVG(overall_score) AS avgScore, "
            + "MAX(overall_score) AS maxScore, COALESCE(SUM(total_duration), 0) AS totalDuration "
            + "FROM interview_record WHERE student_id = #{studentId} AND delete_flag = 0")
    StatsRow selectStats(@Param("studentId") Long studentId);

    /** P-I08 统计行 */
    record StatsRow(long total, BigDecimal avgScore, BigDecimal maxScore, Long totalDuration) {
    }

    /** P-I05 趋势对比：该学员时间上一条已完成面试（不限学科，Q5 定稿） */
    @Select("SELECT overall_score FROM interview_record "
            + "WHERE student_id = #{studentId} AND delete_flag = 0 "
            + "AND overall_score IS NOT NULL AND completed_at < #{completedAt} "
            + "ORDER BY completed_at DESC, id DESC LIMIT 1")
    BigDecimal selectPreviousScore(@Param("studentId") Long studentId,
                                   @Param("completedAt") LocalDateTime completedAt);
}
