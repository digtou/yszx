package com.yunshu.zhixue.modules.route.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.yunshu.zhixue.modules.route.entity.LearningRoute;
import org.apache.ibatis.annotations.Mapper;

/**
 * 学习路线 Mapper（路线无唯一约束，允许重名）。
 */
@Mapper
public interface RouteMapper extends BaseMapper<LearningRoute> {
}
