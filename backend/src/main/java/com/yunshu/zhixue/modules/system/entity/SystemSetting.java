package com.yunshu.zhixue.modules.system.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;

/**
 * 系统设置（schema.sql 5.6）：key-value，空值统一存 NULL（清空语义）。
 */
@Getter
@Setter
@TableName("system_setting")
public class SystemSetting {

    @TableId(type = IdType.AUTO)
    private Long id;

    /** 配置键：site_name / site_description / logo_url / default_avatar */
    private String configKey;

    /** 配置值（文本/URL），空白字符串统一存 NULL */
    private String configValue;

    /** 说明 */
    private String remark;

    private LocalDateTime createdAt;

    private LocalDateTime updatedAt;
}
