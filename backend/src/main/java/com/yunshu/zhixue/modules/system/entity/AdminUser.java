package com.yunshu.zhixue.modules.system.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;

/**
 * 后台用户（schema.sql 5.1）。
 */
@Getter
@Setter
@TableName("admin_user")
public class AdminUser {

    @TableId(type = IdType.AUTO)
    private Long id;

    /** 用户名（登录账号） */
    private String username;

    /** 密码哈希（BCrypt），明文不入库 */
    private String passwordHash;

    /** 手机号（常规用户必填由应用层校验） */
    private String mobile;

    /** 邮箱（选填） */
    private String email;

    /** 角色 → role.id（单角色） */
    private Long roleId;

    /** 状态：1 已启用 / 0 已禁用 */
    private Integer status;

    /** 是否内置账号：1 是（超级管理员） */
    private Integer isBuiltin;

    /** 最后登录时间（UTC） */
    private LocalDateTime lastLoginAt;

    private LocalDateTime createdAt;

    private LocalDateTime updatedAt;

    @TableLogic
    private Integer deleteFlag;
}
