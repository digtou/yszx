package com.yunshu.zhixue.modules.ai.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.yunshu.zhixue.modules.ai.dto.GradeResult;
import com.yunshu.zhixue.modules.ai.dto.InterviewReportDraft;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * AI 面试能力（04 §4.7 修订：P-I03 动态抽题决策 / finish 统一评分 / 报告生成；
 * 02 §4.4 AI 能力层）。
 *
 * <ul>
 *   <li>动态决策（decideNext）与报告生成失败向上抛，由调用方降级（随机抽题）或转 20010；</li>
 *   <li>统一评分（batchGrade）失败逐题降级关键词判分（degraded=true，主流程不阻断）；</li>
 * </ul>
 *
 * <p>本类无库依赖，落库由 interview 模块负责。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class InterviewAiService {

    private static final Pattern JSON_FENCE = Pattern.compile("```(?:json)?\\s*(.*?)```", Pattern.DOTALL);

    /** 出题/报告为长任务，单独放宽超时（默认 30s 不足以生成 15 题） */
    private static final int QUESTION_TIMEOUT_SECONDS = 90;
    private static final int REPORT_TIMEOUT_SECONDS = 60;

    private final AiChatClient chatClient;
    private final ShortAnswerGrader shortAnswerGrader;
    private final ObjectMapper objectMapper = new ObjectMapper();

    /** AI 补生成的快照题（question_id 落库为 null，D4-6） */
    public record GeneratedQuestion(String content, String referenceAnswer) {
    }

    /** 报告生成入参（逐题得分快照，finish/regenerate 共用；introAnswer 可空=重新生成时不可得） */
    public record ReportContext(
            String subjectName,
            String difficultyLabel,
            BigDecimal overallScore,
            List<QuestionReview> reviews,
            /** 开场自我介绍作答（评分上下文，参与「表达沟通」维度） */
            String introAnswer
    ) {
    }

    /** 逐题摘要（题干/作答/得分/评语） */
    public record QuestionReview(String question, String answer, int score, String feedback) {
    }

    // ---------- P-I02 出题 ----------

    /**
     * 生成 count 道面试题（含参考答案）。失败或数量不足向上抛，由调用方转 20009。
     */
    public List<GeneratedQuestion> generateQuestions(String subjectName, String difficultyLabel, int count)
            throws Exception {
        String system = "你是资深的技术面试官，只输出 JSON，不要输出任何其他内容。";
        String prompt = """
                请为「%s」方向生成 %d 道%s难度的面试题，用于 AI 模拟面试。

                要求：
                - 每道题包含题干 content 与参考答案 referenceAnswer
                - 参考答案为 2~5 句中文要点，供评分时对照
                - 题目贴合该技术方向，难度与要求一致，题干简洁明确

                只输出一个 JSON 数组，不要输出任何其他内容，格式：
                [{"content": "<题干>", "referenceAnswer": "<参考答案>"}]""".formatted(
                subjectName, count, difficultyLabel);

        // 模型偶发输出非法 JSON/数量不足 → 重试 2 次，仍失败向上抛（调用方转 20009）
        Exception last = null;
        for (int attempt = 1; attempt <= 2; attempt++) {
            try {
                String text = chatClient.chat(system, prompt, QUESTION_TIMEOUT_SECONDS);
                List<GeneratedQuestion> questions = parseQuestionArray(text);
                if (questions.size() >= count) {
                    return questions.subList(0, count);
                }
                last = new IllegalStateException("AI 出题数量不足: " + questions.size() + "/" + count);
            } catch (Exception e) {
                last = e;
                log.warn("AI 出题第 {} 次失败: {}", attempt, e.getMessage());
            }
        }
        throw last == null ? new IllegalStateException("AI 出题失败") : last;
    }

    private List<GeneratedQuestion> parseQuestionArray(String text) throws Exception {
        String candidate = extractJson(text, '[', ']');
        JsonNode array = objectMapper.readTree(candidate);
        List<GeneratedQuestion> questions = new ArrayList<>();
        for (JsonNode node : array) {
            String content = node.path("content").asText("").trim();
            String reference = node.path("referenceAnswer").asText("").trim();
            if (!content.isBlank() && !reference.isBlank()) {
                questions.add(new GeneratedQuestion(content, reference));
            }
        }
        if (questions.isEmpty()) {
            throw new IllegalStateException("AI 出题输出解析失败");
        }
        return questions;
    }

    // ---------- P-I03 逐题评分 ----------

    /**
     * 面试逐题评分：优先大模型；未配置、调用或解析失败降级关键词判分（degraded=true）。
     * 空作答直接 0 分，不消耗 AI 调用。
     */
    public GradeResult gradeAnswer(String question, String reference, String studentAnswer) {
        if (studentAnswer == null || studentAnswer.isBlank()) {
            return new GradeResult(0, "未作答，本题不得分。", List.of(), false);
        }
        if (chatClient.isConfigured()) {
            for (int attempt = 1; attempt <= 2; attempt++) {
                try {
                    return aiGrade(question, reference, studentAnswer);
                } catch (Exception e) {
                    log.warn("面试逐题 AI 评分第 {} 次失败: {}", attempt, e.getMessage());
                }
            }
            log.warn("面试逐题 AI 评分重试后仍失败，降级关键词判分");
        }
        return shortAnswerGrader.keywordGrade(reference, studentAnswer);
    }

    private GradeResult aiGrade(String question, String reference, String studentAnswer) throws Exception {
        String system = "你是资深的技术面试官，只输出 JSON，不要输出任何其他内容。";
        String prompt = """
                请根据面试题、参考答案和学员作答进行评分。

                评分标准：
                - 得分为 0~10 的整数
                - 要点覆盖全面且准确给 8~10 分；覆盖主要要点给 6~7 分；部分覆盖给 3~5 分；基本未覆盖给 0~2 分
                - 评语一句话中文，指出亮点或主要不足

                只输出一个 JSON 对象，不要输出任何其他内容，格式：
                {"score": <0-10整数>, "feedback": <一句话中文评语>, "referencePoints": [<参考答案关键要点，每项为简短中文短语>]}

                面试题：%s

                参考答案：%s

                学员作答：%s""".formatted(question, reference, studentAnswer);

        String text = chatClient.chat(system, prompt, chatClient.defaultTimeoutSeconds());
        JsonNode node = parseJsonObject(text);
        int score = node.path("score").asInt(-1);
        if (score < 0) {
            score = (int) Math.round(node.path("score").asDouble(-1));
        }
        if (score < 0) {
            throw new IllegalStateException("模型输出缺少 score");
        }
        score = Math.max(0, Math.min(10, score));
        String feedback = node.path("feedback").asText("已收到作答。");
        List<String> points = new ArrayList<>();
        for (JsonNode point : node.path("referencePoints")) {
            String item = point.asText("");
            if (!item.isBlank()) {
                points.add(item.trim());
            }
        }
        return new GradeResult(score, feedback, points, false);
    }

    // ---------- P-I03 动态抽题决策 ----------

    /** 决策入参（由 interview 模块按会话状态组装） */
    public record DecisionContext(
            String subjectName,
            String difficultyLabel,
            /** 主问题目标题量 */
            int totalCount,
            /** 已抽出主问题数 */
            int drawnCount,
            /** 开场自我介绍作答 */
            String introAnswer,
            /** 面试进展块（题干/作答/追问逐条） */
            List<String> historyBlocks,
            /** 当前环节描述（开场白作答完毕 / 第k题作答完毕 / 追问答毕） */
            String currentStage,
            /** 当前主问题已进行的追问轮数 */
            int followupRound,
            /** 题库候选（id + 题干，未使用） */
            List<CandidateItem> candidates
    ) {
    }

    /** 题库候选项 */
    public record CandidateItem(long id, String content) {
    }

    /**
     * 面试决策：追问 / 从题库选下一题 / AI 生成快照题 / 结束。
     *
     * @param action followup | question | generate | done
     */
    public record InterviewDecision(
            String action,
            Long questionId,
            String content,
            String referenceAnswer,
            int round
    ) {
    }

    /**
     * 结合作答上下文决策下一步（需求 3.8.2 修订：题目按自我介绍与上一题作答动态抽取，
     * 每题主问题可 0~2 轮追问）。失败向上抛，由调用方随机抽题/生成兜底。
     */
    public InterviewDecision decideNext(DecisionContext context) throws Exception {
        String system = "你是资深的技术面试官，只输出 JSON，不要输出任何其他内容。";
        String prompt = buildDecisionPrompt(context);

        Exception last = null;
        for (int attempt = 1; attempt <= 2; attempt++) {
            try {
                String text = chatClient.chat(system, prompt, QUESTION_TIMEOUT_SECONDS);
                InterviewDecision decision = parseDecision(text);
                if (decision != null) {
                    return decision;
                }
                last = new IllegalStateException("AI 决策输出不可用");
            } catch (Exception e) {
                last = e;
                log.warn("AI 面试决策第 {} 次失败: {}", attempt, e.getMessage());
            }
        }
        throw last == null ? new IllegalStateException("AI 面试决策失败") : last;
    }

    private String buildDecisionPrompt(DecisionContext c) {
        StringBuilder history = new StringBuilder();
        for (String block : c.historyBlocks()) {
            history.append(block).append('\n');
        }
        StringBuilder candidates = new StringBuilder();
        if (c.candidates().isEmpty()) {
            candidates.append("（题库暂无可用题，请生成）");
        } else {
            for (CandidateItem item : c.candidates()) {
                candidates.append(item.id()).append(": ")
                        .append(truncate(item.content(), 40)).append('\n');
            }
        }
        return """
                你在主持一场「%s」方向、%s 难度的 AI 模拟面试，共 %d 道主问题
                （开场自我介绍与追问均不计入题数，已抽出 %d 道）。

                【学员开场自我介绍】
                %s

                【面试进展】
                %s
                【当前环节】%s
                （当前主问题已追问 %d 轮，每题最多 2 轮）

                【题库候选（未使用，id: 题干）】
                %s

                请只输出一个 JSON 对象决定下一步，格式与规则：
                - 追问（围绕学员刚才的回答深入，简短明确；仅当已追问轮数 < 2 时可用）：
                  {"action":"followup","content":"<追问题干>"}
                - 从题库选下一道主问题（id 必须来自候选列表、不得与已用重复；优先贴合学员技术栈/项目与上一题作答）：
                  {"action":"question","questionId":<id>}
                - 题库无合适题时自行生成（含 2~5 句参考答案）：
                  {"action":"generate","content":"<题干>","referenceAnswer":"<参考答案>"}
                - 已抽出 %d 道主问题且当前题（含追问）作答完毕、不再追问时：
                  {"action":"done"}

                约束：难度与 %s 一致；已抽满 %d 道主问题后禁止 question/generate；
                输出必须是严格合法 JSON，括号逗号配对，无任何其他文字。""".formatted(
                c.subjectName(), c.difficultyLabel(), c.totalCount(), c.drawnCount(),
                c.introAnswer() == null || c.introAnswer().isBlank() ? "（未作答）" : c.introAnswer(),
                history.isEmpty() ? "（尚无）\n" : history.toString(),
                c.currentStage(), c.followupRound(),
                candidates, c.totalCount(), c.difficultyLabel(), c.totalCount());
    }

    private InterviewDecision parseDecision(String text) throws Exception {
        JsonNode node = parseJsonObject(text);
        String action = node.path("action").asText("").trim();
        switch (action) {
            case "followup" -> {
                String content = node.path("content").asText("").trim();
                if (!content.isBlank()) {
                    return new InterviewDecision("followup", null, content, null,
                            node.path("round").asInt(0));
                }
            }
            case "question" -> {
                long questionId = node.path("questionId").asLong(0);
                if (questionId > 0) {
                    return new InterviewDecision("question", questionId, null, null, 0);
                }
            }
            case "generate" -> {
                String content = node.path("content").asText("").trim();
                String reference = node.path("referenceAnswer").asText("").trim();
                if (!content.isBlank() && !reference.isBlank()) {
                    return new InterviewDecision("generate", null, content, reference, 0);
                }
            }
            case "done" -> {
                return new InterviewDecision("done", null, null, null, 0);
            }
            default -> {
                // 未知动作
            }
        }
        return null;
    }

    // ---------- P-I04 统一评分（finish 时批量执行） ----------

    /** 统一评分入参（每道主问题 + 追问上下文） */
    public record BatchGradeItem(
            int order,
            String content,
            String reference,
            String answer,
            /** 追问上下文文本（无追问为空） */
            String followupContext
    ) {
    }

    /** 统一评分结果（与入参 order 一一对应） */
    public record BatchGradeResult(
            int order,
            int score,
            String feedback,
            List<String> referencePoints,
            boolean degraded
    ) {
    }

    /**
     * finish 时对全部主问题统一评分（需求 3.8.2 修订：面试过程中不评分）。
     * 未作答直接 0 分不耗 AI；AI 批量评分失败重试后逐题降级关键词判分，永不抛出。
     */
    public List<BatchGradeResult> batchGrade(String subjectName, String difficultyLabel,
                                             List<BatchGradeItem> items) {
        List<BatchGradeResult> results = new ArrayList<>(items.size());
        List<BatchGradeItem> answered = new ArrayList<>();
        for (BatchGradeItem item : items) {
            if (item.answer() == null || item.answer().isBlank()) {
                results.add(new BatchGradeResult(item.order(), 0, "未作答，本题不得分。",
                        List.of(), false));
            } else {
                answered.add(item);
            }
        }
        if (answered.isEmpty()) {
            results.sort((a, b) -> Integer.compare(a.order(), b.order()));
            return results;
        }

        // 逐题评分（单对象小输出，避免长 JSON 数组被模型输出上限截断；
        // 每题失败重试 2 次 → 仍失败降级关键词判分，永不抛出）
        for (BatchGradeItem item : answered) {
            GradeResult graded = null;
            if (chatClient.isConfigured()) {
                for (int attempt = 1; attempt <= 2; attempt++) {
                    try {
                        graded = aiGrade(item, subjectName, difficultyLabel);
                        break;
                    } catch (Exception e) {
                        log.warn("AI 统一评分 order={} 第 {} 次失败: {}",
                                item.order(), attempt, e.getMessage());
                    }
                }
            }
            if (graded == null) {
                graded = shortAnswerGrader.keywordGrade(
                        item.reference() == null ? "" : item.reference(), item.answer());
            }
            results.add(new BatchGradeResult(item.order(), graded.score(), graded.feedback(),
                    graded.keyPoints(), graded.degraded()));
        }
        results.sort((a, b) -> Integer.compare(a.order(), b.order()));
        return results;
    }

    /** 单题统一评分（含追问上下文）：输出单个小 JSON 对象 */
    private GradeResult aiGrade(BatchGradeItem item, String subjectName,
                                String difficultyLabel) throws Exception {
        String system = "你是资深的技术面试官，只输出 JSON，不要输出任何其他内容。";
        String followupBlock = item.followupContext() == null || item.followupContext().isBlank()
                ? "" : "\n追问上下文（帮助理解回答深度，不单独计分）：\n"
                + truncate(item.followupContext(), 400);
        String prompt = """
                请为「%s」方向、%s 面试的第 %d 题评分。

                评分标准：
                - 得分 0~10 整数；要点覆盖全面 8~10，主要要点 6~7，部分 3~5，基本未覆盖 0~2
                - feedback 一句话中文评语（≤50字）；referencePoints ≤3 个简短要点短语

                只输出一个 JSON 对象，不要输出任何其他内容，格式：
                {"score": <0-10整数>, "feedback": "<评语>", "referencePoints": ["<要点>"]}

                面试题：%s

                参考答案：%s

                学员作答：%s%s""".formatted(
                subjectName, difficultyLabel, item.order(),
                truncate(item.content(), 300),
                truncate(item.reference() == null ? "（无）" : item.reference(), 400),
                truncate(item.answer(), 800), followupBlock);
        String text = chatClient.chat(system, prompt, chatClient.defaultTimeoutSeconds());
        JsonNode node = parseJsonObject(text);
        int score = node.path("score").asInt(-1);
        if (score < 0) {
            score = (int) Math.round(node.path("score").asDouble(-1));
        }
        if (score < 0) {
            throw new IllegalStateException("模型输出缺少 score");
        }
        score = Math.max(0, Math.min(10, score));
        String feedback = node.path("feedback").asText("").trim();
        if (feedback.isBlank()) {
            throw new IllegalStateException("模型输出缺少 feedback");
        }
        List<String> points = new ArrayList<>();
        for (JsonNode point : node.path("referencePoints")) {
            String value = point.asText("");
            if (!value.isBlank()) {
                points.add(value.trim());
            }
        }
        return new GradeResult(score, feedback, points, false);
    }

    // ---------- P-I05 报告生成 ----------

    /**
     * 生成面试报告草稿（6 维评估）。失败向上抛，由调用方转 20010。
     */
    public InterviewReportDraft generateReport(ReportContext context) throws Exception {
        String system = "你是资深的技术面试评估专家，只输出 JSON，不要输出任何其他内容。";
        StringBuilder reviewText = new StringBuilder();
        for (int i = 0; i < context.reviews().size(); i++) {
            QuestionReview review = context.reviews().get(i);
            reviewText.append(String.format("第%d题（%d/10分）：%s%n学员作答：%s%n评语：%s%n%n",
                    i + 1, review.score(),
                    truncate(review.question(), 200),
                    review.answer() == null || review.answer().isBlank() ? "（未作答）" : truncate(review.answer(), 300),
                    truncate(review.feedback(), 200)));
        }
        String introBlock = context.introAnswer() == null || context.introAnswer().isBlank()
                ? "（未保留）"
                : truncate(context.introAnswer(), 500);
        String prompt = """
                请根据以下 AI 模拟面试结果生成面试评估报告。

                技术方向：%s
                难度：%s
                综合评分：%s/10（已作答主问题的平均分；未作答题不计入）

                开场自我介绍（作为评分上下文参与「表达沟通」维度，不单独计分）：
                %s

                逐题结果：
                %s
                要求（控制篇幅，避免超长输出）：
                - dimensions：恰好 6 个能力维度，维度名贴合该技术方向，score 为 0~10 整数
                - strengths：恰好 2 条优点，每条 ≤30 字
                - weaknesses：恰好 2 条待提升项，每条含 issue（≤30字）与 advice（≤40字）
                - suggestions：恰好 2 条改进建议，每条 ≤40 字
                - improveCards：恰好 3 张卡，title 依次为「推荐题目」「推荐课程」「推荐再次面试」，content 各 ≤50 字
                - 输出必须是严格合法的 JSON：括号配对、数组/对象间逗号齐全，字符串内不要出现未转义的引号

                只输出一个 JSON 对象，不要输出任何其他内容，格式：
                {"dimensions":[{"name":"<维度名>","score":<0-10>}],
                 "strengths":["<优点>"],
                 "weaknesses":[{"issue":"<问题>","advice":"<建议>"}],
                 "suggestions":["<建议>"],
                 "improveCards":[{"title":"推荐题目","content":"<文案>"},{"title":"推荐课程","content":"<文案>"},{"title":"推荐再次面试","content":"<文案>"}]}""".formatted(
                context.subjectName(), context.difficultyLabel(),
                context.overallScore().toPlainString(), introBlock, reviewText);

        // 长 JSON 输出偶发括号/逗号错 → 重试 3 次，仍失败向上抛（调用方转 20010）
        Exception last = null;
        for (int attempt = 1; attempt <= 3; attempt++) {
            try {
                String text = chatClient.chat(system, prompt, REPORT_TIMEOUT_SECONDS);
                return parseReportDraft(text);
            } catch (Exception e) {
                last = e;
                log.warn("AI 报告第 {} 次生成失败: {}", attempt, e.getMessage());
            }
        }
        throw last == null ? new IllegalStateException("AI 报告生成失败") : last;
    }

    private InterviewReportDraft parseReportDraft(String text) throws Exception {
        JsonNode node = parseJsonObject(text);

        List<InterviewReportDraft.Dimension> dimensions = new ArrayList<>();
        for (JsonNode dim : node.path("dimensions")) {
            String name = dim.path("name").asText("").trim();
            if (name.isBlank()) {
                continue;
            }
            int score = dim.path("score").asInt(6);
            dimensions.add(new InterviewReportDraft.Dimension(name, Math.max(0, Math.min(10, score))));
        }

        List<String> strengths = readStringArray(node.path("strengths"));
        List<InterviewReportDraft.Weakness> weaknesses = new ArrayList<>();
        for (JsonNode weak : node.path("weaknesses")) {
            String issue = weak.path("issue").asText("").trim();
            if (!issue.isBlank()) {
                weaknesses.add(new InterviewReportDraft.Weakness(
                        issue, weak.path("advice").asText("").trim()));
            }
        }
        List<String> suggestions = readStringArray(node.path("suggestions"));

        List<InterviewReportDraft.Card> cards = new ArrayList<>();
        for (JsonNode card : node.path("improveCards")) {
            String title = card.path("title").asText("").trim();
            String content = card.path("content").asText("").trim();
            if (!title.isBlank() && !content.isBlank()) {
                cards.add(new InterviewReportDraft.Card(title, content));
            }
        }

        // 输出不完整时兜底，保证报告页各区块可渲染（不因模型偶发缺字段而 500）
        if (dimensions.isEmpty()) {
            dimensions = fallbackDimensions(contextScore(node));
        }
        if (strengths.isEmpty()) {
            strengths = List.of("本次面试整体完成度较好，保持练习节奏。");
        }
        if (weaknesses.isEmpty()) {
            weaknesses = List.of(new InterviewReportDraft.Weakness(
                    "部分知识点回答深度不足", "建议对照参考答案补齐关键要点后再练一次。"));
        }
        if (suggestions.isEmpty()) {
            suggestions = List.of("针对得分较低的题目回看参考答案，整理成自己的表达再模拟一遍。");
        }
        if (cards.size() < 3) {
            cards = fallbackCards();
        }
        return new InterviewReportDraft(dimensions, strengths, weaknesses, suggestions, cards);
    }

    private int contextScore(JsonNode node) {
        // 模型偶发把综合评分回传时用于兜底维度；否则默认 6 分档
        return node.path("overallScore").asInt(6);
    }

    private List<InterviewReportDraft.Dimension> fallbackDimensions(int score) {
        List<InterviewReportDraft.Dimension> dims = new ArrayList<>();
        for (String name : List.of("专业基础", "实战应用", "问题分析", "沟通表达", "知识广度", "发展潜力")) {
            dims.add(new InterviewReportDraft.Dimension(name, Math.max(0, Math.min(10, score))));
        }
        return dims;
    }

    private List<InterviewReportDraft.Card> fallbackCards() {
        return List.of(
                new InterviewReportDraft.Card("推荐题目",
                        "到题库中心本方向下，把得分较低的知识点对应题目重点重做一遍。"),
                new InterviewReportDraft.Card("推荐课程",
                        "进入本方向学习路线，优先补齐待提升项相关课程，按顺序学习更稳妥。"),
                new InterviewReportDraft.Card("推荐再次面试",
                        "保持练习节奏，用同一方向再练一场，对比两次报告查看进步。"));
    }

    // ---------- 解析工具 ----------

    private List<String> readStringArray(JsonNode arrayNode) {
        List<String> items = new ArrayList<>();
        for (JsonNode item : arrayNode) {
            String text = item.asText("").trim();
            if (!text.isBlank()) {
                items.add(text);
            }
        }
        return items;
    }

    /** 从模型输出中稳健提取 JSON 对象（容忍代码围栏与前后缀噪声） */
    private JsonNode parseJsonObject(String text) throws Exception {
        String candidate = extractJson(text, '{', '}');
        return objectMapper.readTree(candidate);
    }

    private String extractJson(String text, char open, char close) {
        String candidate = text.trim();
        Matcher fence = JSON_FENCE.matcher(candidate);
        if (fence.find()) {
            candidate = fence.group(1).trim();
        }
        int start = candidate.indexOf(open);
        int end = candidate.lastIndexOf(close);
        if (start < 0 || end <= start) {
            throw new IllegalStateException("模型输出不含 JSON");
        }
        return candidate.substring(start, end + 1);
    }

    private static String truncate(String text, int max) {
        if (text == null) {
            return "";
        }
        return text.length() <= max ? text : text.substring(0, max) + "…";
    }
}
