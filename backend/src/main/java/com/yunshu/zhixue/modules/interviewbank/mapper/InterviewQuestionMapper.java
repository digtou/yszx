package com.yunshu.zhixue.modules.interviewbank.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.yunshu.zhixue.modules.interviewbank.entity.InterviewQuestion;
import org.apache.ibatis.annotations.Mapper;

/**
 * 面试题 Mapper。列表/筛选均为简单条件查询，直接走 BaseMapper。
 */
@Mapper
public interface InterviewQuestionMapper extends BaseMapper<InterviewQuestion> {
}
