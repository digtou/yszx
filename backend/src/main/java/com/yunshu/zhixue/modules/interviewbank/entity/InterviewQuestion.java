package com.yunshu.zhixue.modules.interviewbank.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;

/**
 * 面试题库表（03 §4.2 interview_question）：按学科归属（A2），无独立知识库实体。
 *
 * <p>主题为自由文本（D4-20），不比对词表；status 默认 1 已上架，无上架/下架入口（D3-2）。
 * 来源三字段只讲出处、不随编辑变化（D4-19）：source_type=3 时 source_doc_name 为
 * 上传文件名、source_seq 为文件内数据行序号（表头不计、从 1 开始），文件本身不留存。
 */
@Getter
@Setter
@TableName("interview_question")
public class InterviewQuestion {

    @TableId(type = IdType.AUTO)
    private Long id;

    /** 所属学科 → subject.id */
    private Long subjectId;

    /** 题干 */
    private String content;

    /** 参考答案（可空，保留换行） */
    private String referenceAnswer;

    /** 主题（NULL=未分类，自由文本不比对词表，D4-20） */
    private String topic;

    /** 难度：1 简单 / 2 中等 / 3 困难（默认 2） */
    private Integer difficulty;

    /** 标签（半角逗号分隔多值，可空） */
    private String tags;

    /** 来源：1 知识库文档解析（历史值，不再产生）/ 2 手工录入 / 3 手动导入（Excel） */
    private Integer sourceType;

    /** 来源文档名（Excel 场景为上传文件名；文件不留存，仅留名） */
    private String sourceDocName;

    /** 文档内第 N 题（Excel 场景为数据行序号，表头不计、从 1 开始） */
    private Integer sourceSeq;

    /** 状态：1 已上架 / 2 已下架（默认 1，本模块无上架/下架入口） */
    private Integer status;

    private LocalDateTime createdAt;

    private LocalDateTime updatedAt;

    @TableLogic
    private Integer deleteFlag;
}
