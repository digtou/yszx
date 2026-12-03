package com.yunshu.zhixue.modules.question.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.yunshu.zhixue.modules.question.entity.Question;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

/**
 * 题目 Mapper。统计走单条分组 SQL（避免 N+1）；答题统计取自 practice_record（A-Q03 详情）。
 */
@Mapper
public interface QuestionMapper extends BaseMapper<Question> {

    /** 题目统计（A-Q01 宽口径：仅排除逻辑删除）：按状态/题型一次聚合（无命中时 SUM 为 NULL，须 COALESCE） */
    @Select("SELECT " +
            "COUNT(*) AS total, " +
            "COALESCE(SUM(CASE WHEN status = 1 THEN 1 ELSE 0 END), 0) AS published, " +
            "COALESCE(SUM(CASE WHEN status = 3 THEN 1 ELSE 0 END), 0) AS pending, " +
            "COALESCE(SUM(CASE WHEN type = 1 THEN 1 ELSE 0 END), 0) AS singleCount, " +
            "COALESCE(SUM(CASE WHEN type = 2 THEN 1 ELSE 0 END), 0) AS multiCount, " +
            "COALESCE(SUM(CASE WHEN type = 3 THEN 1 ELSE 0 END), 0) AS judgeCount, " +
            "COALESCE(SUM(CASE WHEN type = 4 THEN 1 ELSE 0 END), 0) AS shortCount " +
            "FROM question WHERE delete_flag = 0")
    QuestionStatsRow stats();

    /** 单题答题统计（A-Q03）：作答数 / 答对数 */
    @Select("SELECT COUNT(*) AS doneCount, " +
            "COALESCE(SUM(CASE WHEN is_correct = 1 THEN 1 ELSE 0 END), 0) AS correctCount " +
            "FROM practice_record WHERE question_id = #{questionId} AND delete_flag = 0")
    PracticeStatsRow practiceStats(@Param("questionId") Long questionId);

    /** 统计聚合结果 */
    record QuestionStatsRow(long total, long published, long pending,
                            long singleCount, long multiCount, long judgeCount, long shortCount) {
    }

    /** 答题统计聚合结果 */
    record PracticeStatsRow(long doneCount, long correctCount) {
    }

    /**
     * 练习候选池（P-P01/P-P02/P-B03~B04）：仅已上架且阶段启用、学科未删除的题目
     * （口径同 P-B03），可选按学科/阶段/题型/难度/id 集合过滤，按 id 升序（顺序练习的「题库顺序」）。
     */
    @Select("<script>" +
            "SELECT q.id, q.stage_id AS stageId, st.subject_id AS subjectId, " +
            "st.name AS stageName, sub.name AS subjectName, " +
            "q.type, q.difficulty, q.content, q.answer, q.analysis, q.tags " +
            "FROM question q " +
            "JOIN stage st ON st.id = q.stage_id AND st.delete_flag = 0 AND st.status = 1 " +
            "JOIN subject sub ON sub.id = st.subject_id AND sub.delete_flag = 0 " +
            "WHERE q.delete_flag = 0 AND q.status = 1 " +
            "<if test='ids != null'> AND q.id IN " +
            "<foreach collection='ids' item='qid' open='(' separator=',' close=')'>#{qid}</foreach></if>" +
            "<if test='subjectId != null'> AND st.subject_id = #{subjectId}</if>" +
            "<if test='stageId != null'> AND q.stage_id = #{stageId}</if>" +
            "<if test='type != null'> AND q.type = #{type}</if>" +
            "<if test='difficulty != null'> AND q.difficulty = #{difficulty}</if>" +
            " ORDER BY q.id ASC" +
            "</script>")
    List<PracticePoolRow> selectPracticePool(@Param("ids") java.util.List<Long> ids,
                                             @Param("subjectId") Long subjectId,
                                             @Param("stageId") Long stageId,
                                             @Param("type") Integer type,
                                             @Param("difficulty") Integer difficulty);

    /** 练习候选池行（答案/解析仅内部判分与登录后详情使用，不随 P-P01 下发前端） */
    record PracticePoolRow(Long id, Long stageId, Long subjectId, String stageName, String subjectName,
                           Integer type, Integer difficulty, String content, String answer,
                           String analysis, String tags) {
    }

    /**
     * P-B03 题目列表分页（公开浏览）：可见口径同练习候选池；
     * keyword 匹配题干或标签；按 id 升序（第 N 题编号即页内顺序）。
     */
    @Select("<script>" +
            "SELECT q.id, q.type, q.difficulty, q.content, q.tags, " +
            "st.name AS stageName, sub.name AS subjectName " +
            "FROM question q " +
            "JOIN stage st ON st.id = q.stage_id AND st.delete_flag = 0 AND st.status = 1 " +
            "JOIN subject sub ON sub.id = st.subject_id AND sub.delete_flag = 0 " +
            "WHERE q.delete_flag = 0 AND q.status = 1 " +
            "<if test='subjectId != null'> AND st.subject_id = #{subjectId}</if>" +
            "<if test='stageId != null'> AND q.stage_id = #{stageId}</if>" +
            "<if test='type != null'> AND q.type = #{type}</if>" +
            "<if test='difficulty != null'> AND q.difficulty = #{difficulty}</if>" +
            "<if test='keyword != null'> AND (q.content LIKE CONCAT('%', #{keyword}, '%') " +
            "OR q.tags LIKE CONCAT('%', #{keyword}, '%'))</if>" +
            " ORDER BY q.id ASC" +
            "</script>")
    Page<PortalQuestionRow> selectPortalQuestionPage(Page<PortalQuestionRow> page,
                                                     @Param("subjectId") Long subjectId,
                                                     @Param("stageId") Long stageId,
                                                     @Param("type") Integer type,
                                                     @Param("difficulty") Integer difficulty,
                                                     @Param("keyword") String keyword);

    /** P-B03 列表行 */
    record PortalQuestionRow(Long id, Integer type, Integer difficulty, String content, String tags,
                             String stageName, String subjectName) {
    }

    /** 批量作答统计（P-B03 doneCount/accuracyRate，避免 N+1） */
    @Select("<script>" +
            "SELECT question_id AS questionId, COUNT(*) AS doneCount, " +
            "COALESCE(SUM(is_correct = 1), 0) AS correctCount " +
            "FROM practice_record WHERE delete_flag = 0 AND question_id IN " +
            "<foreach collection='questionIds' item='qid' open='(' separator=',' close=')'>#{qid}</foreach>" +
            " GROUP BY question_id" +
            "</script>")
    List<PracticeCountRow> countPracticeByQuestionIds(@Param("questionIds") List<Long> questionIds);

    /** 作答统计行 */
    record PracticeCountRow(Long questionId, long doneCount, long correctCount) {
    }

    /** 是否已进入学员错题本（P-B04 inWrongBook；错题表归 study 模块，口径同 practice_record 聚合先例） */
    @Select("SELECT COUNT(*) FROM wrong_question WHERE student_id = #{studentId} " +
            "AND question_id = #{questionId} AND delete_flag = 0")
    long countWrongBook(@Param("studentId") Long studentId, @Param("questionId") Long questionId);
}
