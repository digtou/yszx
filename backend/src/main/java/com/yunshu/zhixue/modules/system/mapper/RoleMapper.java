package com.yunshu.zhixue.modules.system.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.yunshu.zhixue.modules.system.entity.Role;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

/**
 * 角色 Mapper。编码唯一性含逻辑删除行；用户数按角色分组批量统计（避免 N+1）。
 */
@Mapper
public interface RoleMapper extends BaseMapper<Role> {

    @Select("SELECT COUNT(*) FROM role WHERE code = #{code}")
    long countAnyByCode(@Param("code") String code);

    /** 各角色下的未删除用户数 */
    @Select("SELECT role_id AS roleId, COUNT(*) AS cnt FROM admin_user " +
            "WHERE delete_flag = 0 GROUP BY role_id")
    List<RoleUserCount> countUsersGroupByRole();

    /** 分组统计结果 */
    record RoleUserCount(Long roleId, long cnt) {
    }
}
