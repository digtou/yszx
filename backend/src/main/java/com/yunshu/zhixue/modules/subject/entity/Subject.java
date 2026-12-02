package com.yunshu.zhixue.modules.subject.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;

/**
 * 学科（schema.sql 2.1）：名称全局唯一（唯一键不含 delete_flag，已删除同名亦占用）。
 */
@Getter
@Setter
@TableName("subject")
public class Subject {

    @TableId(type = IdType.AUTO)
    private Long id;

    /** 学科名称（全局唯一） */
    private String name;

    /** 学科图标（Emoji） */
    private String icon;

    /** 学科描述 */
    private String description;

    /** 主题色（预置色板，#RRGGBB） */
    private String themeColor;

    /** 排序号（越小越靠前） */
    private Integer sortOrder;

    private LocalDateTime createdAt;

    private LocalDateTime updatedAt;

    @TableLogic
    private Integer deleteFlag;
}
