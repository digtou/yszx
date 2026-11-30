package com.yunshu.zhixue.modules.system.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.yunshu.zhixue.modules.system.entity.AdminUser;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

/**
 * 后台用户 Mapper。唯一性校验含逻辑删除行（03 §6：已删除同名亦占用）。
 */
@Mapper
public interface AdminUserMapper extends BaseMapper<AdminUser> {

    @Select("SELECT COUNT(*) FROM admin_user WHERE username = #{username} " +
            "AND (#{excludeId} IS NULL OR id <> #{excludeId})")
    long countAnyByUsername(@Param("username") String username, @Param("excludeId") Long excludeId);

    @Select("SELECT COUNT(*) FROM admin_user WHERE mobile = #{mobile} " +
            "AND (#{excludeId} IS NULL OR id <> #{excludeId})")
    long countAnyByMobile(@Param("mobile") String mobile, @Param("excludeId") Long excludeId);
}
