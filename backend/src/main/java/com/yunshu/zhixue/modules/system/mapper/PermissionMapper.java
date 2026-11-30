package com.yunshu.zhixue.modules.system.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.yunshu.zhixue.modules.system.entity.Permission;
import org.apache.ibatis.annotations.Mapper;

/**
 * 权限 Mapper（两级权限树，只读字典，9 组 + 33 叶子）。
 */
@Mapper
public interface PermissionMapper extends BaseMapper<Permission> {
}
