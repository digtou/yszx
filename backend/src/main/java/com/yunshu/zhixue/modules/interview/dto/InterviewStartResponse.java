package com.yunshu.zhixue.modules.interview.dto;

/**
 * P-I02 发起面试响应（04 §4.7 修订：动态抽题，发起时仅返回固定开场白，
 * 主问题在作答推进中按上下文从题库逐题抽取）。
 *
 * @param sessionId     会话号（Redis interview:temp:{sessionId}，TTL 24h）
 * @param intro         固定开场白（自我介绍，不计入题量）
 * @param questionCount 主问题目标题量（与请求 count 一致）
 */
public record InterviewStartResponse(String sessionId, Intro intro, int questionCount) {

    /** 开场白（不计题数） */
    public record Intro(String content) {
    }
}
