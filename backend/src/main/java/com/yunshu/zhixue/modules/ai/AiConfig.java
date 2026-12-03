package com.yunshu.zhixue.modules.ai;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Configuration;

/**
 * AI 能力层配置注册（遵循 @ConfigurationProperties 显式注册约定，同 StorageConfig）。
 *
 * <p>ai 模块无状态、无业务库依赖：只接收入参返回结构化结果，落库由调用方负责（02 §4.4）。
 */
@Configuration
@EnableConfigurationProperties(AiProperties.class)
public class AiConfig {
}
