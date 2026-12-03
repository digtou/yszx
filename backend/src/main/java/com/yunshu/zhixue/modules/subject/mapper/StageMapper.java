package com.yunshu.zhixue.modules.subject.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.yunshu.zhixue.modules.subject.entity.Stage;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

/**
 * 阶段 Mapper。(subject_id, name) 唯一性含逻辑删除行（03 §6）；
 * 题目数批量分组取回（A-S02 阶段项 questionCount）。
 */
@Mapper
public interface StageMapper extends BaseMapper<Stage> {

    @Select("SELECT COUNT(*) FROM stage WHERE subject_id = #{subjectId} AND name = #{name} " +
            "AND (#{excludeId} IS NULL OR id <> #{excludeId})")
    long countAnyBySubjectAndName(@Param("subjectId") Long subjectId,
                                  @Param("name") String name,
                                  @Param("excludeId") Long excludeId);

    /** 各阶段未删除题目数 */
    @Select("SELECT stage_id AS stageId, COUNT(*) AS cnt FROM question " +
            "WHERE delete_flag = 0 GROUP BY stage_id")
    List<StageCount> countQuestionsGroupByStage();

    /** 单阶段未删除题目数（删除前检查 A-S11） */
    @Select("SELECT COUNT(*) FROM question WHERE stage_id = #{stageId} AND delete_flag = 0")
    long countQuestionsByStage(@Param("stageId") Long stageId);

    /** 各学科启用阶段数（P-B01 学科栏阶段数量徽标） */
    @Select("SELECT subject_id AS subjectId, COUNT(*) AS cnt FROM stage " +
            "WHERE delete_flag = 0 AND status = 1 GROUP BY subject_id")
    List<StageCount> countEnabledStagesGroupBySubject();

    /** 各阶段已上架题目数（P-B02 阶段行「共 N 题」） */
    @Select("SELECT stage_id AS stageId, COUNT(*) AS cnt FROM question " +
            "WHERE delete_flag = 0 AND status = 1 GROUP BY stage_id")
    List<StageCount> countPublishedQuestionsGroupByStage();

    /** 分组计数结果 */
    record StageCount(Long stageId, long cnt) {
    }
}
