package com.yunshu.zhixue.modules.question.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.yunshu.zhixue.modules.question.entity.QuestionOption;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.util.List;

/**
 * 题目选项 Mapper。
 *
 * <p>差量对齐需感知已逻辑删除行（唯一键不含 delete_flag），提供不过滤 delete_flag 的查询
 * 与复活更新（口径同 course_subject / route_course，03 §4.4）。
 */
@Mapper
public interface QuestionOptionMapper extends BaseMapper<QuestionOption> {

    /** 题目选项（含已逻辑删除行，按 key 升序） */
    @Select("SELECT * FROM question_option WHERE question_id = #{questionId} ORDER BY option_key ASC")
    List<QuestionOption> selectAnyByQuestionId(@Param("questionId") Long questionId);

    /** 批量取题目选项（含已逻辑删除行，供列表/导出聚合，避免 N+1） */
    @Select("<script>" +
            "SELECT * FROM question_option WHERE question_id IN " +
            "<foreach collection='questionIds' item='qid' open='(' separator=',' close=')'>#{qid}</foreach> " +
            "ORDER BY question_id ASC, sort_order ASC" +
            "</script>")
    List<QuestionOption> selectAnyByQuestionIds(@Param("questionIds") List<Long> questionIds);

    /** 复活并更新选项行（编辑差量对齐命中逻辑删除行时使用） */
    @Update("UPDATE question_option SET option_text = #{optionText}, is_correct = #{isCorrect}, " +
            "sort_order = #{sortOrder}, delete_flag = 0 WHERE id = #{id}")
    int reviveAndUpdate(@Param("id") Long id,
                        @Param("optionText") String optionText,
                        @Param("isCorrect") Integer isCorrect,
                        @Param("sortOrder") Integer sortOrder);
}
