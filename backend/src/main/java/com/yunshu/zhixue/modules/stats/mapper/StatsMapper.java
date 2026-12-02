package com.yunshu.zhixue.modules.stats.mapper;

import com.yunshu.zhixue.modules.stats.dto.InterviewRecordRow;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.Collection;
import java.util.List;

/**
 * 学习/面试统计聚合 Mapper（02 §3.2 规则 5：stats 只读各模块数据）。
 *
 * <p>全部为只读聚合 SQL，按学员 id 批量 GROUP BY 取回（调用方按当前页学员 id 传入，
 * 避免 N+1，04 A-U01 注 2）；只计入未删除明细行（delete_flag=0）。
 * 学习天数按 Asia/Shanghai 日界去重：UTC 时间 +8 小时后取日期。
 */
@Mapper
public interface StatsMapper {

    /** 刷题统计（含学习天数）：practiceCount / correctCount / studyDays 按学员聚合 */
    @Select("<script>" +
            "SELECT student_id AS studentId, COUNT(*) AS practiceCount, " +
            "COALESCE(SUM(is_correct), 0) AS correctCount, " +
            "COUNT(DISTINCT DATE(DATE_ADD(practiced_at, INTERVAL 8 HOUR))) AS studyDays " +
            "FROM practice_record WHERE delete_flag = 0 AND student_id IN " +
            "<foreach collection='ids' item='sid' open='(' separator=',' close=')'>#{sid}</foreach> " +
            "GROUP BY student_id</script>")
    List<PracticeStatRow> practiceStats(@Param("ids") Collection<Long> ids);

    /** 面试次数按学员聚合 */
    @Select("<script>" +
            "SELECT student_id AS studentId, COUNT(*) AS cnt FROM interview_record " +
            "WHERE delete_flag = 0 AND student_id IN " +
            "<foreach collection='ids' item='sid' open='(' separator=',' close=')'>#{sid}</foreach> " +
            "GROUP BY student_id</script>")
    List<CountRow> interviewCounts(@Param("ids") Collection<Long> ids);

    /** 已学课程数按学员聚合（route_course_completion） */
    @Select("<script>" +
            "SELECT student_id AS studentId, COUNT(*) AS cnt FROM route_course_completion " +
            "WHERE delete_flag = 0 AND student_id IN " +
            "<foreach collection='ids' item='sid' open='(' separator=',' close=')'>#{sid}</foreach> " +
            "GROUP BY student_id</script>")
    List<CountRow> courseCounts(@Param("ids") Collection<Long> ids);

    /** 该学员面试记录总数（弹窗内分页 total） */
    @Select("SELECT COUNT(*) FROM interview_record WHERE student_id = #{studentId} AND delete_flag = 0")
    long countInterviewRecords(@Param("studentId") Long studentId);

    /** P-H01 平台数据：学员数 / 已上架面试题数 / 面试数 / 好评数（overall_score>=8，D4-3） */
    @Select("SELECT " +
            "(SELECT COUNT(*) FROM student WHERE delete_flag = 0) AS studentCount, " +
            "(SELECT COUNT(*) FROM interview_question WHERE status = 1 AND delete_flag = 0) AS questionCount, " +
            "(SELECT COUNT(*) FROM interview_record WHERE delete_flag = 0) AS interviewCount, " +
            "(SELECT COUNT(*) FROM interview_record WHERE delete_flag = 0 AND overall_score >= 8) AS goodCount")
    PlatformStatsRow platformStats();

    /** P-H02 热门阶段：未删除学科 + 启用阶段，按已上架题目数倒序（题目数子查询单条 SQL 聚合） */
    @Select("SELECT s.id AS stageId, sub.id AS subjectId, sub.name AS subjectName, " +
            "s.name AS stageName, " +
            "(SELECT COUNT(*) FROM question q WHERE q.stage_id = s.id " +
            "AND q.status = 1 AND q.delete_flag = 0) AS questionCount " +
            "FROM stage s INNER JOIN subject sub ON sub.id = s.subject_id AND sub.delete_flag = 0 " +
            "WHERE s.status = 1 AND s.delete_flag = 0 " +
            "ORDER BY questionCount DESC, s.sort_order ASC, s.id ASC")
    List<HotStageRow> hotStages();

    /** P-H03 近 7 天练习：按上海日界（UTC+8）分组，仅返回有练习的日期 */
    @Select("SELECT DATE(DATE_ADD(practiced_at, INTERVAL 8 HOUR)) AS day, COUNT(*) AS cnt " +
            "FROM practice_record WHERE student_id = #{studentId} AND delete_flag = 0 " +
            "AND practiced_at >= #{startUtc} GROUP BY day ORDER BY day ASC")
    List<DayCountRow> weekTrend(@Param("studentId") Long studentId,
                                @Param("startUtc") java.time.LocalDateTime startUtc);

    /** P-H03 连续学习：有练习的上海日期倒序（近 400 天足够覆盖连续天数计算） */
    @Select("SELECT DISTINCT DATE(DATE_ADD(practiced_at, INTERVAL 8 HOUR)) AS day " +
            "FROM practice_record WHERE student_id = #{studentId} AND delete_flag = 0 " +
            "ORDER BY day DESC LIMIT 400")
    List<DayRow> practiceDays(@Param("studentId") Long studentId);

    /** P-H03 新手引导标记（student.guide_finished） */
    @Select("SELECT guide_finished FROM student WHERE id = #{studentId} AND delete_flag = 0")
    Integer guideFinished(@Param("studentId") Long studentId);

    /** P-M01 错题本题数（wrong_question 未删除行，含待复习与已掌握） */
    @Select("SELECT COUNT(*) FROM wrong_question WHERE student_id = #{studentId} AND delete_flag = 0")
    long wrongQuestionCount(@Param("studentId") Long studentId);

    /** P-H01 平台数据行 */
    record PlatformStatsRow(long studentCount, long questionCount, long interviewCount, long goodCount) {
    }

    /** P-H02 热门阶段行 */
    record HotStageRow(Long stageId, Long subjectId, String subjectName, String stageName,
                       long questionCount) {
    }

    /** 按上海日界聚合的日期计数行 */
    record DayCountRow(java.time.LocalDate day, long cnt) {
    }

    /** 有练习的日期行 */
    record DayRow(java.time.LocalDate day) {
    }

    /**
     * 该学员面试记录分页（completed_at DESC, id DESC）。
     * 学科名为历史归属，LEFT JOIN 不过滤已删学科（历史记录如实展示）。
     */
    @Select("SELECT r.id AS id, r.completed_at AS completedAt, s.name AS subjectName, " +
            "r.difficulty AS difficulty, r.question_count AS questionCount, " +
            "r.overall_score AS overallScore " +
            "FROM interview_record r LEFT JOIN subject s ON s.id = r.subject_id " +
            "WHERE r.student_id = #{studentId} AND r.delete_flag = 0 " +
            "ORDER BY r.completed_at DESC, r.id DESC " +
            "LIMIT #{limit} OFFSET #{offset}")
    List<InterviewRecordRow> pageInterviewRecords(@Param("studentId") Long studentId,
                                                  @Param("limit") int limit,
                                                  @Param("offset") long offset);

    /** 刷题统计行 */
    record PracticeStatRow(Long studentId, long practiceCount, long correctCount, long studyDays) {
    }

    /** 通用计数行（interviewCount / courseCount） */
    record CountRow(Long studentId, long cnt) {
    }
}
