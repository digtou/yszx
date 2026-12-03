package com.yunshu.zhixue.modules.interview.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.yunshu.zhixue.common.constant.AppConstants;
import com.yunshu.zhixue.common.constant.RedisKeys;
import com.yunshu.zhixue.common.exception.BizException;
import com.yunshu.zhixue.common.exception.ErrorCode;
import com.yunshu.zhixue.modules.ai.dto.InterviewReportDraft;
import com.yunshu.zhixue.modules.ai.service.InterviewAiService;
import com.yunshu.zhixue.modules.interview.dto.InterviewAdvanceRequest;
import com.yunshu.zhixue.modules.interview.dto.InterviewConfigResponse;
import com.yunshu.zhixue.modules.interview.dto.InterviewFinishResponse;
import com.yunshu.zhixue.modules.interview.dto.InterviewSessionSnapshot;
import com.yunshu.zhixue.modules.interview.dto.InterviewSessionSnapshot.AnswerEntry;
import com.yunshu.zhixue.modules.interview.dto.InterviewSessionSnapshot.FollowupRound;
import com.yunshu.zhixue.modules.interview.dto.InterviewSessionSnapshot.SessionQuestion;
import com.yunshu.zhixue.modules.interview.dto.InterviewStartRequest;
import com.yunshu.zhixue.modules.interview.dto.InterviewStartResponse;
import com.yunshu.zhixue.modules.interview.entity.InterviewQuestionScore;
import com.yunshu.zhixue.modules.interview.entity.InterviewRecord;
import com.yunshu.zhixue.modules.interview.entity.InterviewReport;
import com.yunshu.zhixue.modules.interview.mapper.InterviewQuestionScoreMapper;
import com.yunshu.zhixue.modules.interview.mapper.InterviewRecordMapper;
import com.yunshu.zhixue.modules.interview.mapper.InterviewReportMapper;
import com.yunshu.zhixue.modules.interviewbank.dto.InterviewQuestionBrief;
import com.yunshu.zhixue.modules.interviewbank.dto.InterviewQuestionCandidate;
import com.yunshu.zhixue.modules.interviewbank.service.InterviewQuestionService;
import com.yunshu.zhixue.modules.subject.dto.SubjectDictItem;
import com.yunshu.zhixue.modules.subject.service.SubjectService;
import jakarta.annotation.PreDestroy;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.ThreadLocalRandom;

/**
 * AI 面试会话（04 §4.7 修订 + 需求 3.8.2 修订；D4-4：发起不落库、推进过程写 Redis 暂存、
 * finish 单事务落库并删除暂存；D16：未完成进度仅前端本地）。
 *
 * <ul>
 *   <li>P-I02 发起：扣配额 → 返回固定开场白（自我介绍，不计题数），不预出题；</li>
 *   <li>P-I03 推进（SSE）：每次作答后由 AI 结合上下文决策——追问（每题主问题最多 2 轮、
 *       不计题数）/ 从题库动态抽下一主问题（自我介绍与上一题作答为选题上下文，D4-6）/
 *       全部答完发 done；面试过程中不评分；</li>
 *   <li>P-I04 结束：对已抽主问题统一 AI 评分（失败降级关键词判分）+ AI 报告，
 *       单事务写 record/score/report（question_count = 实际抽出题数）。</li>
 * </ul>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class InterviewSessionService {

    /** 题量白名单（04 §4.7） */
    private static final List<Integer> COUNT_OPTIONS = List.of(3, 5, 8, 10, 15);

    /** 固定开场白（自我介绍，不计入题量，需求 3.8.2 修订） */
    private static final String INTRO_CONTENT =
            "请先介绍一下你自己，以及你熟悉的技术栈和最近所做的项目";

    /** 每道主问题最多追问轮数（需求 3.8.2：一两轮追问，不计题数） */
    private static final int MAX_FOLLOWUP_ROUNDS = 2;

    /** 开场结束语（主问题全部答完，finish 前展示） */
    private static final String DONE_MESSAGE =
            "好的，面试到此结束。感谢你的参与，稍后将对全部回答统一评分并生成面试报告。";

    private static final ZoneId SHANGHAI = ZoneId.of("Asia/Shanghai");

    /** SSE 心跳间隔（04 §2.9：15s 注释行） */
    private static final long HEARTBEAT_SECONDS = 15;

    /** SSE 单请求超时（须大于 AI 决策调用超时） */
    private static final long SSE_TIMEOUT_MILLIS = 180_000L;

    private final StringRedisTemplate redisTemplate;
    private final ObjectMapper objectMapper;
    private final SubjectService subjectService;
    private final InterviewQuestionService interviewQuestionService;
    private final InterviewAiService interviewAiService;
    private final InterviewReportService reportService;
    private final InterviewRecordMapper recordMapper;
    private final InterviewQuestionScoreMapper scoreMapper;
    private final InterviewReportMapper reportMapper;
    private final TransactionTemplate transactionTemplate;

    /** SSE 处理线程（AI 决策阻塞，与心跳线程分离） */
    private final ExecutorService advanceExecutor = Executors.newCachedThreadPool(runnable -> {
        Thread thread = new Thread(runnable, "interview-advance");
        thread.setDaemon(true);
        return thread;
    });

    /** SSE 心跳线程 */
    private final ScheduledExecutorService heartbeatExecutor =
            Executors.newScheduledThreadPool(1, runnable -> {
                Thread thread = new Thread(runnable, "interview-sse-heartbeat");
                thread.setDaemon(true);
                return thread;
            });

    @PreDestroy
    public void shutdown() {
        advanceExecutor.shutdownNow();
        heartbeatExecutor.shutdownNow();
    }

    // ---------- P-I01 面试配置 ----------

    /**
     * 面试配置：技术方向为 8 个 AI 学科（「其他学科」为课程兜底项、不作面试方向，需求 3.8.1）；
     * remainingCount 取 Redis 当日配额（2.12）。
     */
    public InterviewConfigResponse config(Long studentId) {
        List<InterviewConfigResponse.SubjectOption> subjects = subjectService.listDict().stream()
                .filter(s -> !s.name().startsWith("其他学科"))
                .map(s -> new InterviewConfigResponse.SubjectOption(s.id(), s.name()))
                .toList();
        return new InterviewConfigResponse(
                subjects,
                List.of(1, 2, 3),
                AppConstants.INTERVIEW_QUESTION_COUNT_OPTIONS,
                AppConstants.INTERVIEW_DEFAULT_QUESTION_COUNT,
                remainingQuota(studentId),
                AppConstants.INTERVIEW_ANSWER_TIMEOUT_MINUTES);
    }

    // ---------- P-I02 发起面试 ----------

    /**
     * 发起面试：① 校验并扣减当日配额（不足 20007）；② 写 temp（固定开场白，
     * 题目在推进中按作答上下文动态抽取，不预出题）；③ 返回开场白与题量。
     */
    public InterviewStartResponse start(Long studentId, InterviewStartRequest request) {
        if (!COUNT_OPTIONS.contains(request.getCount())) {
            throw BizException.of(ErrorCode.PARAM_INVALID, "面试题目数量可选 3/5/8/10/15");
        }
        SubjectDictItem subject = subjectService.listDict().stream()
                .filter(s -> s.id().equals(request.getSubjectId()))
                .findFirst()
                .orElseThrow(() -> BizException.of(ErrorCode.PARAM_INVALID, "学科不存在"));
        if (subject.name().startsWith("其他学科")) {
            throw BizException.of(ErrorCode.PARAM_INVALID, "该方向不支持 AI 面试");
        }

        acquireQuota(studentId);

        String sessionId = UUID.randomUUID().toString().replace("-", "");
        InterviewSessionSnapshot snapshot = new InterviewSessionSnapshot();
        snapshot.setSessionId(sessionId);
        snapshot.setStudentId(studentId);
        snapshot.setSubjectId(request.getSubjectId());
        snapshot.setDifficulty(request.getDifficulty());
        snapshot.setCount(request.getCount());
        snapshot.setStartedAtMs(System.currentTimeMillis());
        snapshot.setIntroContent(INTRO_CONTENT);
        snapshot.setQuestions(new ArrayList<>());
        snapshot.setAnswers(new HashMap<>());
        snapshot.setFollowups(new HashMap<>());
        snapshot.setUsedQuestionIds(new java.util.HashSet<>());
        try {
            saveSnapshot(snapshot);
        } catch (Exception e) {
            refundQuota(studentId);
            throw e;
        }
        return new InterviewStartResponse(sessionId,
                new InterviewStartResponse.Intro(INTRO_CONTENT), request.getCount());
    }

    // ---------- P-I03 面试推进（SSE） ----------

    /**
     * 提交本轮作答并推进面试（04 §2.9 SSE）：status(analyzing) → question / followup / done。
     * 会话不存在/非本人 → 20008；环节与题号不匹配 → 10000（JSON，流未建立）。
     * 面试过程中不评分（评分统一在 finish）。
     */
    public SseEmitter advance(Long studentId, String sessionId, InterviewAdvanceRequest request) {
        InterviewSessionSnapshot snapshot = loadSession(studentId, sessionId);
        if (Boolean.TRUE.equals(snapshot.getAdvancing())) {
            throw BizException.of(ErrorCode.PARAM_INVALID, "上一作答正在处理，请稍候");
        }
        // 同步校验并保存本轮作答（失败以 JSON 返回，流未建立）；相同作答 = 幂等重推
        boolean redispatch = validateAndSaveAnswer(snapshot, request);
        if (!redispatch) {
            snapshot.setPendingStepJson(null);
        }
        snapshot.setAdvancing(true);
        saveSnapshot(snapshot);

        SseEmitter emitter = new SseEmitter(SSE_TIMEOUT_MILLIS);
        advanceExecutor.execute(() -> {
            try {
                if (redispatch && snapshot.getPendingStepJson() != null) {
                    // 首次已应用下一步但事件未送达：直接重推，避免重复抽题
                    resendPendingStep(emitter, snapshot);
                } else {
                    processAdvance(emitter, snapshot, request);
                }
            } finally {
                snapshot.setAdvancing(false);
                try {
                    saveSnapshot(snapshot);
                } catch (Exception e) {
                    log.warn("推进状态落盘失败: {}", e.getMessage());
                }
            }
        });
        return emitter;
    }

    /**
     * 校验环节并落盘本轮作答（10000 参数错）。
     *
     * @return true = 相同作答的幂等重试（不覆盖已有作答，走 pending 重推）
     */
    private boolean validateAndSaveAnswer(InterviewSessionSnapshot snapshot,
                                          InterviewAdvanceRequest request) {
        String role = request.getRole();
        String answer = request.getStudentAnswer();
        int duration = request.getDurationSeconds() == null || request.getDurationSeconds() < 0
                ? 0 : request.getDurationSeconds();
        int drawn = snapshot.getQuestions().size();

        switch (role) {
            case "intro" -> {
                if (snapshot.getIntroAnswer() != null) {
                    if (answer.equals(snapshot.getIntroAnswer().getStudentAnswer())) {
                        return true;
                    }
                    throw BizException.of(ErrorCode.PARAM_INVALID, "开场白已作答");
                }
                snapshot.setIntroAnswer(new AnswerEntry(answer, duration));
            }
            case "question" -> {
                Integer order = request.getOrder();
                if (drawn == 0 || order == null || order != drawn) {
                    throw BizException.of(ErrorCode.PARAM_INVALID, "题号与当前题不符");
                }
                AnswerEntry existing = snapshot.getAnswers().get(order);
                if (existing != null) {
                    if (answer.equals(existing.getStudentAnswer())) {
                        return true;
                    }
                    throw BizException.of(ErrorCode.PARAM_INVALID, "本题已作答");
                }
                snapshot.getAnswers().put(order, new AnswerEntry(answer, duration));
            }
            case "followup" -> {
                Integer order = request.getOrder();
                if (drawn == 0 || order == null || order != drawn) {
                    throw BizException.of(ErrorCode.PARAM_INVALID, "题号与当前题不符");
                }
                List<FollowupRound> rounds = snapshot.getFollowups().get(order);
                if (rounds == null || rounds.isEmpty()) {
                    throw BizException.of(ErrorCode.PARAM_INVALID, "当前没有待作答的追问");
                }
                FollowupRound last = rounds.get(rounds.size() - 1);
                if (last.getAnswer() != null) {
                    if (answer.equals(last.getAnswer())) {
                        return true;
                    }
                    throw BizException.of(ErrorCode.PARAM_INVALID, "追问已作答");
                }
                last.setAnswer(answer);
                last.setDurationSeconds(duration);
            }
            default -> throw BizException.of(ErrorCode.PARAM_INVALID, "role 取值 intro/question/followup");
        }
        return false;
    }

    /** 推进全流程（异步线程执行；emitter 为跨线程共享的发送监视器） */
    private void processAdvance(SseEmitter emitter, InterviewSessionSnapshot snapshot,
                                InterviewAdvanceRequest request) {
        ScheduledFuture<?> heartbeat = null;
        try {
            sendEvent(emitter, "status", phaseNode("analyzing"));
            final SseEmitter watched = emitter;
            heartbeat = heartbeatExecutor.scheduleAtFixedRate(
                    () -> sendComment(watched, "keep-alive"),
                    HEARTBEAT_SECONDS, HEARTBEAT_SECONDS, TimeUnit.SECONDS);

            NextStep step = resolveNext(snapshot, request);
            applyNextStep(snapshot, step);
            snapshot.setPendingStepJson(writeStep(step));
            saveSnapshot(snapshot);

            if (heartbeat != null) {
                heartbeat.cancel(false);
                heartbeat = null;
            }
            switch (step.kind()) {
                case FOLLOWUP -> sendEvent(emitter, "followup", followupNode(step));
                case DRAW -> sendEvent(emitter, "question", questionNode(step.question()));
                case DONE -> {
                    ObjectNode node = objectMapper.createObjectNode();
                    node.put("message", DONE_MESSAGE);
                    sendEvent(emitter, "done", node);
                }
            }
            emitter.complete();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            sendError(emitter, ErrorCode.AI_SERVICE_UNAVAILABLE, "面试推进被中断，请重试");
        } catch (Exception e) {
            if (isClientGone(e)) {
                log.debug("面试推进连接中断: {}", e.getMessage());
                return;
            }
            log.warn("面试推进失败: {}", e.getMessage());
            if (e instanceof BizException biz) {
                sendError(emitter, biz.getErrorCode(), biz.getMessage());
            } else {
                sendError(emitter, ErrorCode.AI_SERVICE_UNAVAILABLE, "AI 面试官思考失败，请重试");
            }
        } finally {
            if (heartbeat != null) {
                heartbeat.cancel(false);
            }
        }
    }

    /** 下一步（追问 / 抽题 / 结束） */
    private record NextStep(Kind kind, String followupContent, int followupRound,
                            SessionQuestion question) {

        enum Kind {FOLLOWUP, DRAW, DONE}

        static NextStep followup(String content, int round) {
            return new NextStep(Kind.FOLLOWUP, content, round, null);
        }

        static NextStep draw(SessionQuestion question) {
            return new NextStep(Kind.DRAW, null, 0, question);
        }

        static NextStep done() {
            return new NextStep(Kind.DONE, null, 0, null);
        }
    }

    /**
     * 决策下一步：AI 结合自我介绍与作答上下文决策（decideNext），
     * 服务端强制规则——开场必出题、每题追问 ≤2 轮、抽满题量后必须结束；
     * AI 失败/选题无效时随机抽题库，题库耗尽则 AI 生成，均不可用 → 20009。
     */
    private NextStep resolveNext(InterviewSessionSnapshot snapshot,
                                 InterviewAdvanceRequest request) throws Exception {
        int drawn = snapshot.getQuestions().size();
        int count = snapshot.getCount();
        boolean intro = "intro".equals(request.getRole());
        int currentOrder = drawn;
        int rounds = 0;
        if (!intro && drawn > 0) {
            List<FollowupRound> list = snapshot.getFollowups().get(currentOrder);
            rounds = list == null ? 0 : list.size();
        }

        // AI 决策（失败为 null，走兜底）
        InterviewAiService.InterviewDecision decision = null;
        try {
            decision = interviewAiService.decideNext(buildDecisionContext(
                    snapshot, request, intro, currentOrder, rounds));
        } catch (Exception e) {
            log.warn("AI 面试决策失败，走服务端兜底: {}", e.getMessage());
        }

        // 规则 1：开场白作答完毕 → 必须出第 1 道主问题（不接受追问/结束）
        if (intro) {
            return resolveDraw(decision, snapshot);
        }
        // 规则 2：追问仅在轮数未满时生效
        if (decision != null && "followup".equals(decision.action())
                && rounds < MAX_FOLLOWUP_ROUNDS
                && decision.content() != null && !decision.content().isBlank()) {
            return NextStep.followup(decision.content(), rounds + 1);
        }
        // 规则 3：已抽满题量 → 结束
        if (drawn >= count) {
            return NextStep.done();
        }
        // 规则 4：AI 说 done 但未抽满 → 继续出题；否则按决策抽题/兜底
        return resolveDraw(decision, snapshot);
    }

    /** 解析抽题决策：AI 选题 id 有效 → 题库；AI 生成 → 快照题；否则随机题库 → AI 生成 → 20009 */
    private NextStep resolveDraw(InterviewAiService.InterviewDecision decision,
                                 InterviewSessionSnapshot snapshot) throws Exception {
        int nextOrder = snapshot.getQuestions().size() + 1;

        // AI 指定题库题 id 且有效未用 → 直接用
        if (decision != null && "question".equals(decision.action())
                && decision.questionId() != null) {
            Optional<InterviewQuestionBrief> picked = validCandidate(snapshot, decision.questionId());
            if (picked.isPresent()) {
                InterviewQuestionBrief brief = picked.get();
                snapshot.getUsedQuestionIds().add(brief.id());
                return NextStep.draw(new SessionQuestion(nextOrder, brief.id(), brief.content(),
                        brief.referenceAnswer(), "bank"));
            }
        }
        // AI 直接生成的快照题
        if (decision != null && "generate".equals(decision.action())
                && decision.content() != null && !decision.content().isBlank()
                && decision.referenceAnswer() != null && !decision.referenceAnswer().isBlank()) {
            return NextStep.draw(new SessionQuestion(nextOrder, null, decision.content(),
                    decision.referenceAnswer(), "ai"));
        }
        // 兜底 1：剩余题库随机抽（D4-6 题库为主）
        List<InterviewQuestionCandidate> remaining = remainingCandidates(snapshot);
        if (!remaining.isEmpty()) {
            InterviewQuestionCandidate pick = remaining
                    .get(ThreadLocalRandom.current().nextInt(remaining.size()));
            Optional<InterviewQuestionBrief> maybe = interviewQuestionService.getPublished(pick.id());
            if (maybe.isPresent()) {
                InterviewQuestionBrief brief = maybe.get();
                snapshot.getUsedQuestionIds().add(brief.id());
                return NextStep.draw(new SessionQuestion(nextOrder, brief.id(), brief.content(),
                        brief.referenceAnswer(), "bank"));
            }
        }
        // 兜底 2：题库耗尽 → AI 生成快照题
        try {
            String subjectName = subjectName(snapshot.getSubjectId());
            List<InterviewAiService.GeneratedQuestion> generated = interviewAiService
                    .generateQuestions(subjectName,
                            InterviewReportService.difficultyLabel(snapshot.getDifficulty()), 1);
            InterviewAiService.GeneratedQuestion item = generated.get(0);
            return NextStep.draw(new SessionQuestion(nextOrder, null, item.content(),
                    item.referenceAnswer(), "ai"));
        } catch (Exception e) {
            log.warn("AI 生成面试题失败: {}", e.getMessage());
            throw BizException.of(ErrorCode.QUESTION_POOL_INSUFFICIENT);
        }
    }

    /** 题库选题有效性：存在、已上架、同学科同难度、未使用 */
    private Optional<InterviewQuestionBrief> validCandidate(InterviewSessionSnapshot snapshot,
                                                            Long questionId) {
        if (snapshot.getUsedQuestionIds().contains(questionId)) {
            return Optional.empty();
        }
        Optional<InterviewQuestionBrief> found = interviewQuestionService.getPublished(questionId);
        if (found.isEmpty()) {
            return Optional.empty();
        }
        InterviewQuestionBrief brief = found.get();
        boolean matches = snapshot.getSubjectId().equals(brief.subjectId())
                && snapshot.getDifficulty().equals(brief.difficulty());
        return matches ? found : Optional.empty();
    }

    /** 未使用的题库候选（同学科同难度） */
    private List<InterviewQuestionCandidate> remainingCandidates(InterviewSessionSnapshot snapshot) {
        return interviewQuestionService
                .listCandidates(snapshot.getSubjectId(), snapshot.getDifficulty()).stream()
                .filter(c -> !snapshot.getUsedQuestionIds().contains(c.id()))
                .toList();
    }

    /** 决策上下文：自我介绍 + 逐题作答与追问 + 当前环节 + 题库候选 */
    private InterviewAiService.DecisionContext buildDecisionContext(
            InterviewSessionSnapshot snapshot, InterviewAdvanceRequest request,
            boolean intro, int currentOrder, int rounds) {
        List<String> history = new ArrayList<>();
        for (SessionQuestion question : snapshot.getQuestions()) {
            AnswerEntry answer = snapshot.getAnswers().get(question.getOrder());
            StringBuilder block = new StringBuilder();
            block.append("第").append(question.getOrder()).append("题：")
                    .append(question.getContent());
            block.append("\n学员作答：").append(answer == null ? "（未作答）"
                    : answer.getStudentAnswer());
            List<FollowupRound> list = snapshot.getFollowups().get(question.getOrder());
            if (list != null) {
                for (int i = 0; i < list.size(); i++) {
                    block.append("\n追问").append(i + 1).append("：")
                            .append(list.get(i).getContent());
                    block.append("\n学员：").append(list.get(i).getAnswer() == null
                            ? "（未作答）" : list.get(i).getAnswer());
                }
            }
            history.add(block.toString());
        }

        String stage;
        if (intro) {
            stage = "开场自我介绍已作答完毕，请抽取第 1 道主问题。";
        } else if ("followup".equals(request.getRole())) {
            stage = "第 " + currentOrder + " 题的追问第 " + rounds + " 轮已作答完毕。";
        } else {
            stage = "第 " + currentOrder + " 题已作答完毕。";
        }

        List<InterviewAiService.CandidateItem> candidates = remainingCandidates(snapshot).stream()
                .map(c -> new InterviewAiService.CandidateItem(c.id(), c.content()))
                .toList();

        AnswerEntry introAnswer = snapshot.getIntroAnswer();
        return new InterviewAiService.DecisionContext(
                subjectName(snapshot.getSubjectId()),
                InterviewReportService.difficultyLabel(snapshot.getDifficulty()),
                snapshot.getCount(),
                snapshot.getQuestions().size(),
                introAnswer == null ? null : introAnswer.getStudentAnswer(),
                history,
                stage,
                rounds,
                candidates);
    }

    /** 应用决策：抽题入列表 / 追问轮次入表 */
    private void applyNextStep(InterviewSessionSnapshot snapshot, NextStep step) {
        switch (step.kind()) {
            case DRAW -> snapshot.getQuestions().add(step.question());
            case FOLLOWUP -> snapshot.getFollowups()
                    .computeIfAbsent(currentOrder(snapshot), k -> new ArrayList<>())
                    .add(new FollowupRound(step.followupContent(), null, null));
            case DONE -> {
                // 无状态变更
            }
        }
    }

    /** 当前主问题号 = 最近抽出的题号 */
    private int currentOrder(InterviewSessionSnapshot snapshot) {
        return snapshot.getQuestions().size();
    }

    /** 序列化下一步（幂等重推用） */
    private String writeStep(NextStep step) throws Exception {
        ObjectNode node = objectMapper.createObjectNode();
        node.put("kind", step.kind().name());
        if (step.followupContent() != null) {
            node.put("followupContent", step.followupContent());
            node.put("followupRound", step.followupRound());
        }
        if (step.question() != null) {
            node.put("order", step.question().getOrder());
            node.put("content", step.question().getContent());
            node.put("source", step.question().getSource());
            if (step.question().getQuestionId() != null) {
                node.put("questionId", step.question().getQuestionId());
            }
            if (step.question().getReferenceAnswer() != null) {
                node.put("referenceAnswer", step.question().getReferenceAnswer());
            }
        }
        return objectMapper.writeValueAsString(node);
    }

    /** 重推已应用的下一步（相同作答幂等重试场景，不重复决策） */
    private void resendPendingStep(SseEmitter emitter, InterviewSessionSnapshot snapshot) {
        try {
            com.fasterxml.jackson.databind.JsonNode node =
                    objectMapper.readTree(snapshot.getPendingStepJson());
            String kind = node.path("kind").asText("");
            switch (kind) {
                case "DRAW" -> {
                    Long questionId = node.has("questionId") && !node.path("questionId").isNull()
                            ? node.path("questionId").asLong() : null;
                    SessionQuestion question = new SessionQuestion(
                            node.path("order").asInt(),
                            questionId,
                            node.path("content").asText(""),
                            node.has("referenceAnswer") && !node.path("referenceAnswer").isNull()
                                    ? node.path("referenceAnswer").asText() : null,
                            node.path("source").asText("bank"));
                    sendEvent(emitter, "question", questionNode(question));
                }
                case "FOLLOWUP" -> {
                    ObjectNode data = objectMapper.createObjectNode();
                    data.put("content", node.path("followupContent").asText(""));
                    data.put("round", node.path("followupRound").asInt(1));
                    sendEvent(emitter, "followup", data);
                }
                default -> {
                    ObjectNode data = objectMapper.createObjectNode();
                    data.put("message", DONE_MESSAGE);
                    sendEvent(emitter, "done", data);
                }
            }
            emitter.complete();
        } catch (Exception e) {
            log.warn("重推面试步骤失败: {}", e.getMessage());
            sendError(emitter, ErrorCode.AI_SERVICE_UNAVAILABLE, "面试推进失败，请重试");
        }
    }

    // ---------- P-I04 结束面试（统一评分） ----------

    /**
     * 结束面试：对已抽出的主问题统一 AI 评分（失败逐题降级关键词判分）→ AI 报告草稿
     * （失败 20010、temp 保留可重试）→ 单事务写 record(N 题) + score + report → 删 temp。
     * 未作答题 score=0；question_count = 实际抽出题数。
     */
    public InterviewFinishResponse finish(Long studentId, String sessionId) {
        InterviewSessionSnapshot snapshot = loadSession(studentId, sessionId);
        List<SessionQuestion> questions = snapshot.getQuestions();
        if (questions.isEmpty()) {
            throw BizException.of(ErrorCode.PARAM_INVALID, "尚未开始正式面试，无法生成报告");
        }
        // 并发保护：客户端超时重试时避免重复落库（成功路径删除 temp，无需回滚标记）
        if (Boolean.TRUE.equals(snapshot.getAdvancing())) {
            throw BizException.of(ErrorCode.PARAM_INVALID, "报告正在生成中，请稍候");
        }
        snapshot.setAdvancing(true);
        saveSnapshot(snapshot);
        try {
            return doFinish(studentId, snapshot, questions);
        } catch (RuntimeException e) {
            // 失败（如 20010）：清除标记允许再次 finish 重试
            snapshot.setAdvancing(false);
            try {
                saveSnapshot(snapshot);
            } catch (Exception ignored) {
                // 暂存写回失败时保持原状，下次进入仍可重试
            }
            throw e;
        }
    }

    private InterviewFinishResponse doFinish(Long studentId, InterviewSessionSnapshot snapshot,
                                             List<SessionQuestion> questions) {
        String subjectName = subjectName(snapshot.getSubjectId());
        String difficultyLabel = InterviewReportService.difficultyLabel(snapshot.getDifficulty());

        // 统一评分入参（含追问上下文）
        List<InterviewAiService.BatchGradeItem> gradeItems = new ArrayList<>();
        for (SessionQuestion question : questions) {
            AnswerEntry answer = snapshot.getAnswers().get(question.getOrder());
            gradeItems.add(new InterviewAiService.BatchGradeItem(
                    question.getOrder(), question.getContent(), question.getReferenceAnswer(),
                    answer == null ? null : answer.getStudentAnswer(),
                    buildFollowupContext(snapshot, question.getOrder())));
        }
        List<InterviewAiService.BatchGradeResult> grades =
                interviewAiService.batchGrade(subjectName, difficultyLabel, gradeItems);
        Map<Integer, InterviewAiService.BatchGradeResult> gradeByOrder = new HashMap<>();
        for (InterviewAiService.BatchGradeResult grade : grades) {
            gradeByOrder.put(grade.order(), grade);
        }

        // 逐题组装（未作答 score=0，保证回放完整）
        List<InterviewQuestionScore> scoreRows = new ArrayList<>();
        // 口径（报告页评分说明）：综合评分 = 已作答主问题的平均分；
        // 已抽出但未作答的记 0 分并给出评语落行（回放可见），但不参与平均分
        BigDecimal answeredScoreSum = BigDecimal.ZERO;
        int answeredCount = 0;
        for (SessionQuestion question : questions) {
            AnswerEntry answer = snapshot.getAnswers().get(question.getOrder());
            InterviewAiService.BatchGradeResult grade = gradeByOrder.get(question.getOrder());
            int score = grade == null ? 0 : grade.score();
            boolean answered = answer != null && answer.getStudentAnswer() != null
                    && !answer.getStudentAnswer().isBlank();
            if (answered) {
                answeredCount++;
                answeredScoreSum = answeredScoreSum.add(BigDecimal.valueOf(score));
            }

            InterviewQuestionScore row = new InterviewQuestionScore();
            row.setQuestionOrder(question.getOrder());
            row.setQuestionId(question.getQuestionId());
            row.setQuestionText(question.getContent());
            row.setStudentAnswer(answer == null ? null : answer.getStudentAnswer());
            row.setScore(BigDecimal.valueOf(score));
            row.setAiFeedback(grade == null ? null : grade.feedback());
            scoreRows.add(row);
        }
        int drawn = questions.size();
        BigDecimal overallScore = answeredCount == 0 ? BigDecimal.ZERO
                : answeredScoreSum.divide(BigDecimal.valueOf(answeredCount), 1, RoundingMode.HALF_UP);
        long reportedDuration = sumDurations(snapshot);
        final long totalDuration = reportedDuration > 0 ? reportedDuration
                : Math.max(1, (System.currentTimeMillis() - snapshot.getStartedAtMs()) / 1000);

        // AI 报告草稿（事务外调用；失败 20010、temp 保留可重试）
        List<InterviewAiService.QuestionReview> reviews = new ArrayList<>();
        for (InterviewQuestionScore row : scoreRows) {
            InterviewAiService.BatchGradeResult grade = gradeByOrder.get(row.getQuestionOrder());
            reviews.add(new InterviewAiService.QuestionReview(
                    row.getQuestionText(), row.getStudentAnswer(),
                    row.getScore().intValue(),
                    grade == null ? "" : grade.feedback()));
        }
        AnswerEntry introAnswer = snapshot.getIntroAnswer();
        InterviewReportDraft draft = generateDraftOrFail(snapshot, overallScore, reviews,
                answeredCount, introAnswer == null ? null : introAnswer.getStudentAnswer());

        // 单事务一次性落库（D4-4）
        LocalDateTime startedAt = Instant.ofEpochMilli(snapshot.getStartedAtMs())
                .atZone(ZoneOffset.UTC).toLocalDateTime();
        LocalDateTime completedAt = LocalDateTime.now(ZoneOffset.UTC);

        Long[] holder = new Long[1];
        transactionTemplate.executeWithoutResult(status -> {
            InterviewRecord record = new InterviewRecord();
            record.setStudentId(studentId);
            record.setSubjectId(snapshot.getSubjectId());
            record.setDifficulty(snapshot.getDifficulty());
            record.setQuestionCount(drawn);
            record.setOverallScore(overallScore);
            record.setTotalDuration((int) totalDuration);
            record.setStartedAt(startedAt);
            record.setCompletedAt(completedAt);
            recordMapper.insert(record);

            for (InterviewQuestionScore row : scoreRows) {
                row.setInterviewRecordId(record.getId());
            }
            scoreMapper.batchInsert(scoreRows);

            InterviewReport report = reportService.applyDraft(new InterviewReport(), draft);
            report.setInterviewRecordId(record.getId());
            reportMapper.insert(report);
            holder[0] = report.getId();
        });

        // 落库成功后删除暂存（失败仅告警：重复 finish 会 20008 兜底）
        try {
            redisTemplate.delete(tempKey(snapshot.getSessionId()));
        } catch (Exception e) {
            log.warn("面试暂存删除失败: {}", e.getMessage());
        }
        return new InterviewFinishResponse(holder[0], overallScore);
    }

    /** 追问上下文文本（评分辅助；追问内容不单独落库） */
    private String buildFollowupContext(InterviewSessionSnapshot snapshot, int order) {
        List<FollowupRound> rounds = snapshot.getFollowups().get(order);
        if (rounds == null || rounds.isEmpty()) {
            return "";
        }
        StringBuilder context = new StringBuilder();
        for (int i = 0; i < rounds.size(); i++) {
            context.append("追问").append(i + 1).append("：")
                    .append(rounds.get(i).getContent());
            context.append(" / 学员：").append(rounds.get(i).getAnswer() == null
                    ? "（未作答）" : rounds.get(i).getAnswer()).append('\n');
        }
        return context.toString();
    }

    /** 累计用时：开场白 + 各主问题 + 各追问轮的作答时长之和（秒） */
    private long sumDurations(InterviewSessionSnapshot snapshot) {
        long sum = 0L;
        if (snapshot.getIntroAnswer() != null && snapshot.getIntroAnswer().getDurationSeconds() != null) {
            sum += snapshot.getIntroAnswer().getDurationSeconds();
        }
        for (AnswerEntry entry : snapshot.getAnswers().values()) {
            if (entry.getDurationSeconds() != null) {
                sum += entry.getDurationSeconds();
            }
        }
        for (List<FollowupRound> rounds : snapshot.getFollowups().values()) {
            for (FollowupRound round : rounds) {
                if (round.getDurationSeconds() != null) {
                    sum += round.getDurationSeconds();
                }
            }
        }
        return sum;
    }

    /** 报告草稿生成；AI 失败 → 20010（temp 保留，可再次 finish 重试） */
    private InterviewReportDraft generateDraftOrFail(InterviewSessionSnapshot snapshot,
                                                     BigDecimal overallScore,
                                                     List<InterviewAiService.QuestionReview> reviews,
                                                     int answeredCount,
                                                     String introAnswer) {
        try {
            return interviewAiService.generateReport(new InterviewAiService.ReportContext(
                    subjectName(snapshot.getSubjectId()),
                    InterviewReportService.difficultyLabel(snapshot.getDifficulty()),
                    overallScore, reviews, introAnswer));
        } catch (Exception e) {
            log.warn("AI 面试报告生成失败（已作答 {}/{}）: {}",
                    answeredCount, snapshot.getCount(), e.getMessage());
            throw BizException.of(ErrorCode.AI_SERVICE_UNAVAILABLE);
        }
    }

    // ---------- 配额（04 §2.12：每日 5 次，TTL 至上海次日 0 点） ----------

    private String quotaKey(Long studentId) {
        LocalDate today = LocalDate.now(SHANGHAI);
        return RedisKeys.INTERVIEW_QUOTA + studentId + ":" +
                String.format("%04d%02d%02d", today.getYear(), today.getMonthValue(), today.getDayOfMonth());
    }

    /** 扣减当日配额：超限先回滚计数再抛 20007（429） */
    private void acquireQuota(Long studentId) {
        String key = quotaKey(studentId);
        Long used = redisTemplate.opsForValue().increment(key);
        if (used != null && used == 1L) {
            LocalDateTime dayEnd = LocalDate.now(SHANGHAI).plusDays(1).atStartOfDay();
            long ttl = Duration.between(Instant.now(),
                    dayEnd.atZone(SHANGHAI).toInstant()).getSeconds();
            redisTemplate.expire(key, Duration.ofSeconds(Math.max(ttl, 60)));
        }
        if (used != null && used > AppConstants.INTERVIEW_DAILY_QUOTA) {
            redisTemplate.opsForValue().decrement(key);
            throw BizException.of(ErrorCode.INTERVIEW_QUOTA_EXHAUSTED);
        }
    }

    /** 发起失败退还配额（不消耗学员当日次数） */
    private void refundQuota(Long studentId) {
        try {
            redisTemplate.opsForValue().decrement(quotaKey(studentId));
        } catch (Exception e) {
            log.warn("面试配额退还失败: {}", e.getMessage());
        }
    }

    private long remainingQuota(Long studentId) {
        String raw = redisTemplate.opsForValue().get(quotaKey(studentId));
        long used = 0L;
        if (raw != null) {
            try {
                used = Long.parseLong(raw);
            } catch (NumberFormatException ignored) {
                used = 0L;
            }
        }
        return Math.max(0, AppConstants.INTERVIEW_DAILY_QUOTA - used);
    }

    // ---------- 会话暂存 ----------

    private String tempKey(String sessionId) {
        return RedisKeys.INTERVIEW_TEMP + sessionId;
    }

    private void saveSnapshot(InterviewSessionSnapshot snapshot) {
        try {
            String json = objectMapper.writeValueAsString(snapshot);
            redisTemplate.opsForValue().set(tempKey(snapshot.getSessionId()), json,
                    Duration.ofHours(AppConstants.INTERVIEW_TEMP_TTL_HOURS));
        } catch (Exception e) {
            throw new IllegalStateException("面试会话暂存失败", e);
        }
    }

    /** 读取并校验会话归属（不存在/过期/非本人 → 20008，不暴露他人会话） */
    private InterviewSessionSnapshot loadSession(Long studentId, String sessionId) {
        if (sessionId == null || sessionId.isBlank()) {
            throw BizException.of(ErrorCode.INTERVIEW_SESSION_MISSING);
        }
        String json = redisTemplate.opsForValue().get(tempKey(sessionId));
        if (json == null) {
            throw BizException.of(ErrorCode.INTERVIEW_SESSION_MISSING);
        }
        InterviewSessionSnapshot snapshot;
        try {
            snapshot = objectMapper.readValue(json, InterviewSessionSnapshot.class);
        } catch (Exception e) {
            throw BizException.of(ErrorCode.INTERVIEW_SESSION_MISSING);
        }
        if (!studentId.equals(snapshot.getStudentId())) {
            throw BizException.of(ErrorCode.INTERVIEW_SESSION_MISSING);
        }
        return snapshot;
    }

    private String subjectName(Long subjectId) {
        return subjectService.listDict().stream()
                .filter(s -> s.id().equals(subjectId))
                .map(SubjectDictItem::name)
                .findFirst().orElse("");
    }

    private boolean isClientGone(Throwable e) {
        for (Throwable cause = e; cause != null; cause = cause.getCause()) {
            if (cause instanceof java.io.IOException) {
                return true;
            }
        }
        return false;
    }

    // ---------- SSE 帧（04 §2.9 修订：status → question/followup/done/error） ----------

    private ObjectNode phaseNode(String phase) {
        ObjectNode node = objectMapper.createObjectNode();
        node.put("phase", phase);
        return node;
    }

    private ObjectNode questionNode(SessionQuestion question) {
        ObjectNode node = objectMapper.createObjectNode();
        node.put("order", question.getOrder());
        node.put("content", question.getContent());
        node.put("source", question.getSource());
        return node;
    }

    private ObjectNode followupNode(NextStep step) {
        ObjectNode node = objectMapper.createObjectNode();
        node.put("content", step.followupContent());
        node.put("round", step.followupRound());
        return node;
    }

    /** 事件帧：event:{name}\ndata:{json}\n\n（emitter 加锁，心跳与推进线程串行发送） */
    private void sendEvent(SseEmitter emitter, String event, Object data) throws Exception {
        String json = objectMapper.writeValueAsString(data);
        synchronized (emitter) {
            emitter.send(SseEmitter.event().name(event).data(json));
        }
    }

    /** 心跳注释行：: keep-alive（04 §2.9） */
    private void sendComment(SseEmitter emitter, String comment) {
        try {
            synchronized (emitter) {
                emitter.send(SseEmitter.event().comment(comment));
            }
        } catch (Exception ignored) {
            // 客户端已断开：由推进线程的发送异常收尾
        }
    }

    /** 中途业务错误帧后关闭流（04 §2.9 error 事件） */
    private void sendError(SseEmitter emitter, ErrorCode code, String message) {
        try {
            ObjectNode node = objectMapper.createObjectNode();
            node.put("code", code.getCode());
            node.put("message", message);
            sendEvent(emitter, "error", node);
            emitter.complete();
        } catch (Exception ignored) {
            try {
                emitter.complete();
            } catch (Exception ignoredAgain) {
                // 已关闭
            }
        }
    }
}
