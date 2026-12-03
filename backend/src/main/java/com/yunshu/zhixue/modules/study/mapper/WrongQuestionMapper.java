package com.yunshu.zhixue.modules.study.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.yunshu.zhixue.modules.study.entity.WrongQuestion;
import org.apache.ibatis.annotations.Mapper;

/**
 * 错题本 Mapper（每人每题一行；错题重做池按 last_wrong_at 倒序取待复习项）。
 */
@Mapper
public interface WrongQuestionMapper extends BaseMapper<WrongQuestion> {
}
