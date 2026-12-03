/**
 * interview 领域模块（02 §3.1 / §3.2）：AI 面试配置、会话、逐题评分、报告、记录。
 *
 * <p>包内分层：controller/portal · service · mapper · entity · dto。
 * 模块间单向依赖（interview → interviewbank/subject/ai 经 Service+DTO 取数，
 * 不跨模块直连 Mapper）；AI 调用统一走 ai 能力层，本模块不感知协议细节。
 */
package com.yunshu.zhixue.modules.interview;
