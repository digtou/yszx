package com.yunshu.zhixue.modules.system.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;

/**
 * 操作日志（schema.sql 5.5）：审计表，无逻辑删除，清空=物理删除（03 §6 例外）。
 */
@Getter
@Setter
@TableName("operation_log")
public class OperationLog {

    @TableId(type = IdType.AUTO)
    private Long id;

    /** 操作人 → admin_user.id */
    private Long userId;

    /** 操作人用户名快照 */
    private String username;

    /** 操作类型：登录/登出/新增/修改/删除/禁用启用/导出/其他 */
    private String action;

    /** 操作对象类型（中文枚举） */
    private String targetType;

    /** 操作对象描述 */
    private String targetName;

    /** IP 地址 */
    private String ip;

    private LocalDateTime createdAt;
}
