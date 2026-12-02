package com.yunshu.zhixue.modules.question.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.yunshu.zhixue.modules.question.entity.Question;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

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
}
