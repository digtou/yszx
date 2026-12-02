package com.yunshu.zhixue.modules.student.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;

/**
 * 学员表（03 §4.1 student）：学员端账号，手机号为登录账号。
 *
 * <p>`passwordHash` 仅用于登录校验，绝不进入任何管理端 DTO；
 * status 1 已启用 / 0 禁用（禁用后学员端登录返回 20005，04 A-U02 注 3）。
 */
@Getter
@Setter
@TableName("student")
public class Student {

    @TableId(type = IdType.AUTO)
    private Long id;

    /** 手机号（11 位，登录账号） */
    private String mobile;

    /** BCrypt 密码哈希（不出任何接口） */
    private String passwordHash;

    /** 昵称（个人中心可编辑） */
    private String nickname;

    /** 头像 URL（MinIO，可空） */
    private String avatar;

    /** 邮箱（可空） */
    private String email;

    /** 性别：0 保密 / 1 男 / 2 女 */
    private Integer gender;

    /** 学科偏好 → subject.id（可空） */
    private Long preferredSubjectId;

    /** 新手引导是否看过 */
    private Integer guideFinished;

    /** 状态：1 已启用 / 0 已禁用 */
    private Integer status;

    /** 最后登录（UTC，可空） */
    private LocalDateTime lastLoginAt;

    private LocalDateTime createdAt;

    private LocalDateTime updatedAt;

    @TableLogic
    private Integer deleteFlag;
}
