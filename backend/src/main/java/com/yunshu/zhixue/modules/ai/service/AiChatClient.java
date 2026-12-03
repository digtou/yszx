package com.yunshu.zhixue.modules.ai.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.yunshu.zhixue.modules.ai.AiProperties;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;

import java.util.Locale;
import java.util.concurrent.TimeUnit;

/**
 * 协议无关的大模型单轮对话客户端（02 D15：协议层解耦，切换供应商只改配置）。
 *
 * <p>base-url 含 "anthropic" → Anthropic Messages 协议（/v1/messages + x-api-key）；
 * 否则 → OpenAI 兼容协议（/chat/completions + Bearer）。本类无库依赖，
 * 未配置或调用失败向上抛，由调用方决定降级策略。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AiChatClient {

    private static final String ANTHROPIC_VERSION = "2023-06-01";

    private final AiProperties properties;
    private final ObjectMapper objectMapper = new ObjectMapper();

    /** 是否已配置可用的模型服务 */
    public boolean isConfigured() {
        return properties.isConfigured();
    }

    /** 默认超时（取配置的单次调用超时秒数） */
    public int defaultTimeoutSeconds() {
        return properties.getTimeoutSeconds();
    }

    /**
     * 单轮对话：system + user 提示词 → 模型文本回复。
     *
     * @param timeoutSeconds 单次调用超时秒数（出题/报告等长任务可传更大值）
     * @throws Exception 未配置、网络失败或返回为空（由调用方降级或转业务错误码）
     */
    public String chat(String systemPrompt, String userPrompt, int timeoutSeconds) throws Exception {
        if (!properties.isConfigured()) {
            throw new IllegalStateException("AI 未配置");
        }
        boolean anthropic = properties.getBaseUrl().toLowerCase(Locale.ROOT).contains("anthropic");
        return anthropic
                ? callAnthropic(systemPrompt, userPrompt, timeoutSeconds)
                : callOpenAi(systemPrompt, userPrompt, timeoutSeconds);
    }

    /** OpenAI 兼容协议：POST {base}/chat/completions → choices[0].message.content */
    private String callOpenAi(String systemPrompt, String userPrompt, int timeoutSeconds) throws Exception {
        String endpoint = trimTrailingSlash(properties.getBaseUrl()) + "/chat/completions";
        var requestNode = objectMapper.createObjectNode();
        requestNode.put("model", properties.getModel());
        requestNode.put("temperature", 0.2);
        var messages = requestNode.putArray("messages");
        messages.addObject().put("role", "system").put("content", systemPrompt);
        messages.addObject().put("role", "user").put("content", userPrompt);
        String body = objectMapper.writeValueAsString(requestNode);

        String response = restClient(timeoutSeconds).post()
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
    private String callAnthropic(String systemPrompt, String userPrompt, int timeoutSeconds) throws Exception {
        String endpoint = trimTrailingSlash(properties.getBaseUrl()) + "/v1/messages";
        var requestNode = objectMapper.createObjectNode();
        requestNode.put("model", properties.getModel());
        // 报告/统一评分为长 JSON 输出，2048 会被截断导致解析失败 → 放宽到 8192
        requestNode.put("max_tokens", 8192);
        requestNode.put("temperature", 0.2);
        requestNode.put("system", systemPrompt);
        requestNode.putArray("messages")
                .addObject().put("role", "user").put("content", userPrompt);
        String body = objectMapper.writeValueAsString(requestNode);

        String response = restClient(timeoutSeconds).post()
                .uri(endpoint)
                .header("x-api-key", properties.getApiKey())
                .header("anthropic-version", ANTHROPIC_VERSION)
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
        throw new IllegalStateException("大模型不含文本块");
    }

    private RestClient restClient(int timeoutSeconds) {
        SimpleClientHttpRequestFactory requestFactory = new SimpleClientHttpRequestFactory();
        long millis = TimeUnit.SECONDS.toMillis(Math.max(1, timeoutSeconds));
        requestFactory.setConnectTimeout((int) millis);
        requestFactory.setReadTimeout((int) millis);
        return RestClient.builder().requestFactory(requestFactory).build();
    }

    private static String trimTrailingSlash(String url) {
        return url.endsWith("/") ? url.substring(0, url.length() - 1) : url;
    }
}
