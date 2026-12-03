package com.yunshu.zhixue.modules.study.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.yunshu.zhixue.modules.study.entity.PracticeRecord;
import org.apache.ibatis.annotations.Mapper;

/**
 * 刷题作答明细 Mapper（学习统计事实来源，聚合查询见 stats 模块）。
 */
@Mapper
public interface PracticeRecordMapper extends BaseMapper<PracticeRecord> {
}
