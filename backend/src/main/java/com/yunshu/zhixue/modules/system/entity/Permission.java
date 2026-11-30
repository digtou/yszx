package com.yunshu.zhixue.modules.system.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;

/**
 * 权限（schema.sql 5.3）：两级权限树，9 组节点 + 33 操作点。
 */
@Getter
@Setter
@TableName("permission")
public class Permission {

    @TableId(type = IdType.AUTO)
    private Long id;

    /** 父节点 → permission.id；NULL=组节点 */
    private Long parentId;

    /** 组名 / 权限点名称 */
    private String name;

    /** 权限编码（如 question:view） */
    private String code;

    /** 类型：1 组（菜单级）/ 2 操作点 */
    private Integer type;

    private Integer sortOrder;

    private LocalDateTime createdAt;

    private LocalDateTime updatedAt;

    @TableLogic
    private Integer deleteFlag;
}
