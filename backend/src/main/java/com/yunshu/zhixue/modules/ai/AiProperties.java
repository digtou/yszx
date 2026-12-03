package com.yunshu.zhixue.modules.ai;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * 大模型接入配置（02 D15：OpenAI 兼容协议、国内可直连、密钥走环境变量不落库）。
 *
 * <p>base-url / model / api-key 任一为空即视为「未配置」，简答批改自动降级为关键词判分
 * （04 §4.4 P-P02 规则②）。切换供应商只改配置，不改代码。
 */
@Data
@ConfigurationProperties(prefix = "app.ai")
public class AiProperties {

    /** OpenAI 兼容端点，如 https://api.example.com/v1（APP_AI_BASE_URL） */
    private String baseUrl;

    /** 模型名（APP_AI_MODEL） */
    private String model;

    /** 调用密钥（APP_AI_API_KEY） */
    private String apiKey;

    /** 单次调用超时秒数 */
    private int timeoutSeconds = 30;

    /** 是否已配置可用的模型服务 */
    public boolean isConfigured() {
        return baseUrl != null && !baseUrl.isBlank()
                && model != null && !model.isBlank()
                && apiKey != null && !apiKey.isBlank();
    }
}
