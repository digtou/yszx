package com.yunshu.zhixue.modules.interview.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;

/**
 * 面试报告（schema.sql 4.4，1:1 interview_record；各 JSON 列由 ai 层草稿序列化写入）。
 */
@Getter
@Setter
@TableName("interview_report")
public class InterviewReport {

    @TableId(type = IdType.AUTO)
    private Long id;

    /** 面试记录 → interview_record.id（唯一） */
    private Long interviewRecordId;

    /** 6 维能力分析 JSON：[{"name","score"}] */
    private String radarJson;

    /** 优点 JSON：["..."] */
    private String strengths;

    /** 待提升 JSON：[{"issue","advice"}] */
    private String weaknesses;

    /** 改进建议 JSON：["..."] */
    private String suggestions;

    /** 3 张能力提升卡 JSON：[{"title","content"}] */
    private String improvementCardsJson;

    private LocalDateTime createdAt;

    private LocalDateTime updatedAt;

    @TableLogic
    private Integer deleteFlag;
}
