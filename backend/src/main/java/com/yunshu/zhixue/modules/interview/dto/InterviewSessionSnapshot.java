package com.yunshu.zhixue.modules.interview.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 面试会话快照（Redis {@code interview:temp:{sessionId}}，TTL 24h，D4-4：发起不落库、
 * 推进过程写此暂存、finish 单事务落库后删除）。
 *
 * <p>动态面试流程（需求 3.8.2 修订）：开场自我介绍（不计题数）→ 按作答上下文逐题
 * 从题库动态抽题 → 每题主问题可 0~2 轮追问（不计题数）→ 全部答完后 finish 时
 * 统一评分。题目含 referenceAnswer 仅存服务端，不下发前端。
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class InterviewSessionSnapshot {

    private String sessionId;

    /** 会话归属学员（越权校验） */
    private Long studentId;

    private Long subjectId;

    /** 难度 1/2/3 */
    private Integer difficulty;

    /** 主问题目标题量（开场白与追问不计入） */
    private Integer count;

    /** 发起时间（epoch millis，算累计时长兜底） */
    private Long startedAtMs;

    /** 固定开场白题干（不计题数） */
    private String introContent;

    /** 开场白作答 */
    private AnswerEntry introAnswer;

    /** 已抽出的主问题（按 order 递增，动态追加） */
    private List<SessionQuestion> questions = new ArrayList<>();

    /** 主问题作答（key = order） */
    private Map<Integer, AnswerEntry> answers = new LinkedHashMap<>();

    /** 每题主问题的追问轮次（key = order；每轮含 AI 追问题干与学员作答） */
    private Map<Integer, List<FollowupRound>> followups = new LinkedHashMap<>();

    /** 已使用的题库题 id（防重复抽题） */
    private Set<Long> usedQuestionIds = new HashSet<>();

    /** 已应用但可能未推送成功的下一步（JSON，相同作答重试时重推，防 SSE 中断卡死） */
    private String pendingStepJson;

    /** 是否有推进在处理中（同题重复提交保护） */
    private Boolean advancing;

    /** 作答项（主问题/开场白通用） */
    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class AnswerEntry {

        private String studentAnswer;

        /** 本轮作答用时（秒） */
        private Integer durationSeconds;
    }

    /** 追问轮次：AI 先给出追问题干，学员作答回填 */
    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class FollowupRound {

        private String content;

        private String answer;

        private Integer durationSeconds;
    }

    /** 面试题目快照（含参考答案，评分对照） */
    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class SessionQuestion {

        /** 题号 1 起（动态抽题时赋值） */
        private Integer order;

        /** 题库题 id（null = AI 快照题，落库 question_id 置空，D4-6） */
        private Long questionId;

        private String content;

        private String referenceAnswer;

        /** bank 题库 / ai AI 生成 */
        private String source;
    }
}
