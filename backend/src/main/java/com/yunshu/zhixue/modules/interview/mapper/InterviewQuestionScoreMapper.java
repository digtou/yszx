package com.yunshu.zhixue.modules.interview.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.yunshu.zhixue.modules.interview.entity.InterviewQuestionScore;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.math.BigDecimal;
import java.util.List;

/**
 * 面试逐题评分 Mapper（P-I04 finish 单事务批量写入）。
 */
@Mapper
public interface InterviewQuestionScoreMapper extends BaseMapper<InterviewQuestionScore> {

    /** 批量插入逐题评分（单条 SQL，避免循环单条插入） */
    @Insert("<script>"
            + "INSERT INTO interview_question_score "
            + "(interview_record_id, question_order, question_id, question_text, "
            + "student_answer, score, ai_feedback, created_at, updated_at, delete_flag) VALUES "
            + "<foreach collection='rows' item='row' separator=','>"
            + "(#{row.interviewRecordId}, #{row.questionOrder}, #{row.questionId}, "
            + "#{row.questionText}, #{row.studentAnswer}, #{row.score}, #{row.aiFeedback}, "
            + "UTC_TIMESTAMP(), UTC_TIMESTAMP(), 0)"
            + "</foreach>"
            + "</script>")
    void batchInsert(@Param("rows") List<InterviewQuestionScore> rows);

    /** P-I05 逐题回放行（按题号升序） */
    @Select("SELECT question_order AS questionOrder, question_text AS questionText, "
            + "student_answer AS studentAnswer, score AS score, ai_feedback AS aiFeedback, "
            + "question_id AS questionId "
            + "FROM interview_question_score "
            + "WHERE interview_record_id = #{recordId} AND delete_flag = 0 "
            + "ORDER BY question_order ASC")
    java.util.List<ScoreRow> selectByRecordId(@Param("recordId") Long recordId);

    /** P-I05 回放行（questionId null = 快照题，用于 aiCoverage 统计） */
    record ScoreRow(Integer questionOrder, String questionText, String studentAnswer,
                    BigDecimal score, String aiFeedback, Long questionId) {
    }
}
