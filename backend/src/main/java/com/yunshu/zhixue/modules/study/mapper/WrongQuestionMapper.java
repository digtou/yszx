package com.yunshu.zhixue.modules.study.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.yunshu.zhixue.modules.study.entity.WrongQuestion;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

/**
 * 错题本 Mapper（每人每题一行）。
 *
 * <p>P-W02 列表分页：join 生效题目（可见口径同 P-B03：已上架 + 阶段启用 + 学科未删除，
 * 题目已删除的幽灵错题行天然排除），支持状态/题型/近 N 天过滤与两种排序。
 */
@Mapper
public interface WrongQuestionMapper extends BaseMapper<WrongQuestion> {

    /**
     * P-W02 错题列表分页。
     *
     * @param status 1 待复习 / 2 已掌握（null=全部）
     * @param type   题型 1~4（null=全部）
     * @param days   近 N 天（7|30，按 last_wrong_at 滚动窗口；null=全部）
     * @param sort   recent（最近答错倒序）/ count（错误次数倒序）
     */
    @Select("<script>" +
            "SELECT w.id, w.question_id AS questionId, w.error_count AS errorCount, " +
            "w.corrected_count AS correctedCount, w.status, " +
            "w.last_wrong_at AS lastWrongAt, w.last_answer AS lastAnswer " +
            "FROM wrong_question w " +
            "JOIN question q ON q.id = w.question_id AND q.delete_flag = 0 AND q.status = 1 " +
            "JOIN stage st ON st.id = q.stage_id AND st.delete_flag = 0 AND st.status = 1 " +
            "JOIN subject sub ON sub.id = st.subject_id AND sub.delete_flag = 0 " +
            "WHERE w.student_id = #{studentId} AND w.delete_flag = 0 " +
            "<if test='status != null'> AND w.status = #{status}</if>" +
            "<if test='type != null'> AND q.type = #{type}</if>" +
            "<if test='days != null'> AND w.last_wrong_at >= " +
            "DATE_SUB(UTC_TIMESTAMP(), INTERVAL #{days} DAY)</if>" +
            "<choose>" +
            "<when test=\"'count'.equals(sort)\">" +
            "ORDER BY w.error_count DESC, w.last_wrong_at DESC, w.id DESC" +
            "</when>" +
            "<otherwise>ORDER BY w.last_wrong_at DESC, w.id DESC</otherwise>" +
            "</choose>" +
            "</script>")
    Page<WrongBookRow> selectWrongBookPage(Page<WrongBookRow> page,
                                            @Param("studentId") Long studentId,
                                            @Param("status") Integer status,
                                            @Param("type") Integer type,
                                            @Param("days") Integer days,
                                            @Param("sort") String sort);

    /** P-W02 列表行（题目内容/选项/答案经 question 模块 Service 取回） */
    record WrongBookRow(Long id, Long questionId, Integer errorCount, Integer correctedCount,
                        Integer status, java.time.LocalDateTime lastWrongAt, String lastAnswer) {
    }
}
