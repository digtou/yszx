package com.yunshu.zhixue.modules.student.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.yunshu.zhixue.modules.student.entity.Student;
import org.apache.ibatis.annotations.Mapper;

/**
 * 学员 Mapper。列表筛选（昵称/手机号模糊 + 状态）走 BaseMapper 分页；
 * 学习统计由 stats 模块聚合（02 §3.2 不跨模块直连 Mapper）。
 */
@Mapper
public interface StudentMapper extends BaseMapper<Student> {
}
