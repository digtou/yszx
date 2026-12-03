package com.yunshu.zhixue.modules.ai.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.yunshu.zhixue.modules.ai.AiProperties;
import com.yunshu.zhixue.modules.ai.dto.GradeResult;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 简答批改（04 §4.4 P-P02 规则②；02 §4.4 AI 能力层）。
 *
 * <p>已配置大模型 → 走 OpenAI 兼容 chat/completions，要求结构化 JSON 输出（题干 + 参考答案 +
 * 学员作答 → 0~10 分/评语/关键要点）；未配置、调用失败或解析失败 → 关键词规则判分降级，
 * 结果标记 degraded=true（前端提示「仅供参考」）。本类无库依赖，落库由调用方负责。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ShortAnswerGrader {

    private static final Pattern JSON_FENCE = Pattern.compile("```(?:json)?\\s*(.*?)```", Pattern.DOTALL);

    /** 判分关键词停用词（无判分意义的高频虚词） */
    private static final Set<String> STOPWORDS = Set.of(
            "我们", "你们", "他们", "这个", "那个", "一个", "可以", "进行", "使用", "通过",
            "以及", "或者", "因为", "所以", "如果", "但是", "而且", "没有", "需要", "应该",
            "the", "and", "for", "with", "that", "this", "from", "are", "was", "were");

    private final AiProperties properties;
    private final ObjectMapper objectMapper = new ObjectMapper();

    /**
     * 批改简答：优先大模型，失败降级关键词判分（永不抛出，除入参非法外）。
     *
     * @param content      题干
     * @param reference    参考答案（调用方保证非空）
     * @param studentAnswer 学员作答（调用方保证非空）
     */
    public GradeResult grade(String content, String reference, String studentAnswer) {
        if (properties.isConfigured()) {
            try {
                return aiGrade(content, reference, studentAnswer);
            } catch (Exception e) {
                log.warn("简答 AI 批改失败，降级关键词判分: {}", e.getMessage());
            }
        }
        return keywordGrade(reference, studentAnswer);
    }

    // ---------- 大模型路径 ----------

    private static final String SYSTEM_PROMPT =
            "你是资深的编程面试阅卷老师，只输出 JSON，不要输出任何其他内容。";

    private GradeResult aiGrade(String content, String reference, String studentAnswer) throws Exception {
        String prompt = """
                你是资深的编程面试阅卷老师。请根据题干、参考答案和学员作答进行评分。

                评分标准：
                - 得分为 0~10 的整数，6 分及以上视为通过
                - 重点考察学员作答是否覆盖参考答案中的关键要点，表述不求逐字一致
                - 要点覆盖全面且准确给 8~10 分；覆盖主要要点给 6~7 分；部分覆盖给 3~5 分；基本未覆盖给 0~2 分

                只输出一个 JSON 对象，不要输出任何其他内容，格式：
                {"score": <0-10整数>, "feedback": <一句话中文评语>, "keyPoints": [<关键要点，每项为简短中文短语>]}

                题干：%s

                参考答案：%s

                学员作答：%s""".formatted(content, reference, studentAnswer);

        // base-url 含 anthropic → Anthropic Messages 协议；否则 OpenAI 兼容协议（02 D15 协议层解耦）
        String text = properties.getBaseUrl().toLowerCase(Locale.ROOT).contains("anthropic")
                ? callAnthropic(prompt)
                : callOpenAi(prompt);
        return parseGradeJson(text);
    }

    /** OpenAI 兼容协议：POST {base}/chat/completions → choices[0].message.content */
    private String callOpenAi(String prompt) throws Exception {
        String endpoint = trimTrailingSlash(properties.getBaseUrl()) + "/chat/completions";
        String body;
        try {
            var requestNode = objectMapper.createObjectNode();
            requestNode.put("model", properties.getModel());
            requestNode.put("temperature", 0.2);
            var messages = requestNode.putArray("messages");
            messages.addObject().put("role", "system").put("content", SYSTEM_PROMPT);
            messages.addObject().put("role", "user").put("content", prompt);
            body = objectMapper.writeValueAsString(requestNode);
        } catch (Exception e) {
            throw new IllegalStateException("构造批改请求失败", e);
        }

        String response = restClient().post()
                .uri(endpoint)
                .header("Authorization", "Bearer " + properties.getApiKey())
                .header("Content-Type", "application/json")
                .body(body)
                .retrieve()
                .body(String.class);
        if (response == null || response.isBlank()) {
            throw new IllegalStateException("大模型返回为空");
        }
        JsonNode root = objectMapper.readTree(response);
        return root.path("choices").path(0).path("message").path("content").asText("");
    }

    /** Anthropic Messages 协议：POST {base}/v1/messages → content[0].text（base-url 含 anthropic 时启用） */
    private String callAnthropic(String prompt) throws Exception {
        String endpoint = trimTrailingSlash(properties.getBaseUrl()) + "/v1/messages";
        String body;
        try {
            var requestNode = objectMapper.createObjectNode();
            requestNode.put("model", properties.getModel());
            requestNode.put("max_tokens", 1024);
            requestNode.put("temperature", 0.2);
            requestNode.put("system", SYSTEM_PROMPT);
            requestNode.putArray("messages")
                    .addObject().put("role", "user").put("content", prompt);
            body = objectMapper.writeValueAsString(requestNode);
        } catch (Exception e) {
            throw new IllegalStateException("构造批改请求失败", e);
        }

        String response = restClient().post()
                .uri(endpoint)
                .header("x-api-key", properties.getApiKey())
                .header("anthropic-version", "2023-06-01")
                .header("Content-Type", "application/json")
                .body(body)
                .retrieve()
                .body(String.class);
        if (response == null || response.isBlank()) {
            throw new IllegalStateException("大模型返回为空");
        }
        JsonNode root = objectMapper.readTree(response);
        for (JsonNode block : root.path("content")) {
            if ("text".equals(block.path("type").asText(""))) {
                String text = block.path("text").asText("");
                if (!text.isBlank()) {
                    return text;
                }
            }
        }
        throw new IllegalStateException("大模型返回不含文本块: " + truncate(response, 120));
    }

    private RestClient restClient() {
        SimpleClientHttpRequestFactory requestFactory = new SimpleClientHttpRequestFactory();
        requestFactory.setConnectTimeout((int) java.util.concurrent.TimeUnit.SECONDS
                .toMillis(properties.getTimeoutSeconds()));
        requestFactory.setReadTimeout((int) java.util.concurrent.TimeUnit.SECONDS
                .toMillis(properties.getTimeoutSeconds()));
        return RestClient.builder().requestFactory(requestFactory).build();
    }

    /** 从模型输出中稳健提取 JSON（容忍代码围栏与前后缀噪声），解析失败向上抛由调用方降级 */
    private GradeResult parseGradeJson(String text) throws Exception {
        String candidate = text.trim();
        Matcher fence = JSON_FENCE.matcher(candidate);
        if (fence.find()) {
            candidate = fence.group(1).trim();
        }
        int start = candidate.indexOf('{');
        int end = candidate.lastIndexOf('}');
        if (start < 0 || end <= start) {
            throw new IllegalStateException("模型输出不含 JSON: " + truncate(text, 80));
        }
        JsonNode node = objectMapper.readTree(candidate.substring(start, end + 1));
        int score = node.path("score").asInt(-1);
        if (score < 0) {
            // 少数模型会输出 0.0~10.0 浮点
            score = (int) Math.round(node.path("score").asDouble(-1));
        }
        if (score < 0) {
            throw new IllegalStateException("模型输出缺少 score");
        }
        score = Math.max(0, Math.min(10, score));
        String feedback = node.path("feedback").asText("已收到作答，详见关键要点。");
        List<String> keyPoints = new ArrayList<>();
        for (JsonNode kp : node.path("keyPoints")) {
            String item = kp.asText("");
            if (!item.isBlank()) {
                keyPoints.add(item.trim());
            }
        }
        if (keyPoints.isEmpty()) {
            keyPoints.add(feedback);
        }
        return new GradeResult(score, feedback, keyPoints, false);
    }

    // ---------- 关键词降级路径 ----------

    /** 关键词规则判分：参考答案要点覆盖率折算 0~10 分，关键要点按 ✓/✗ 标记命中 */
    GradeResult keywordGrade(String reference, String studentAnswer) {
        String answer = studentAnswer.toLowerCase(Locale.ROOT);
        List<String> keywords = extractKeywords(reference);
        List<String> segments = splitSegments(reference);

        if (keywords.isEmpty()) {
            // 参考答案过短无法提取要点：按基础完成度给分，仍标记降级
            return new GradeResult(studentAnswer.trim().length() >= 10 ? 5 : 0,
                    "参考答案要点过短，已按基础完成度给分，仅供参考。", List.of("参考答案过短"), true);
        }

        long hit = keywords.stream().filter(answer::contains).count();
        int score = (int) Math.round(hit * 10.0 / keywords.size());

        List<String> keyPoints = new ArrayList<>();
        for (String segment : segments) {
            if (keyPoints.size() >= 5) {
                break;
            }
            List<String> segKeywords = extractKeywords(segment);
            if (segKeywords.isEmpty()) {
                continue;
            }
            long segHit = segKeywords.stream().filter(answer::contains).count();
            boolean covered = segHit * 2 >= segKeywords.size();
            keyPoints.add((covered ? "✓ " : "✗ ") + segment.trim());
        }
        if (keyPoints.isEmpty()) {
            keyPoints.add((score >= 6 ? "✓ " : "✗ ") + truncate(reference, 40));
        }

        String feedback;
        if (score >= 8) {
            feedback = "回答全面，参考答案中的关键要点基本覆盖。";
        } else if (score >= 6) {
            feedback = "回答基本正确，覆盖主要要点，可再补充遗漏细节。";
        } else if (score >= 3) {
            feedback = "覆盖部分要点，建议对照参考答案补充完善。";
        } else {
            feedback = "回答与参考答案差距较大，建议重新复习该知识点。";
        }
        return new GradeResult(score, feedback, keyPoints, true);
    }

    /** 参考答案关键词：按非中英数字切分，保留有意义词并去重（保序） */
    private List<String> extractKeywords(String text) {
        Set<String> keywords = new LinkedHashSet<>();
        for (String token : text.split("[^\\p{L}\\p{N}+#.]+")) {
            String word = token.trim().toLowerCase(Locale.ROOT);
            if (word.length() < 2 || STOPWORDS.contains(word)) {
                continue;
            }
            // 纯数字（如版本号外的孤立数字）判分意义弱，跳过
            if (word.chars().allMatch(Character::isDigit)) {
                continue;
            }
            keywords.add(word);
        }
        return new ArrayList<>(keywords);
    }

    /** 参考答案按句拆分为要点段（供关键要点 ✓/✗ 展示） */
    private List<String> splitSegments(String reference) {
        List<String> segments = new ArrayList<>();
        for (String part : reference.split("[。；;\\n]+")) {
            String segment = part.trim();
            if (segment.length() >= 4) {
                segments.add(segment);
            }
        }
        return segments;
    }

    private static String trimTrailingSlash(String url) {
        return url.endsWith("/") ? url.substring(0, url.length() - 1) : url;
    }

    private static String truncate(String text, int max) {
        if (text == null) {
            return "";
        }
        return text.length() <= max ? text : text.substring(0, max) + "…";
    }
}
