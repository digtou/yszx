package com.yunshu.zhixue.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.data.redis.core.StringRedisTemplate;

import java.nio.charset.StandardCharsets;

/**
 * Redis 配置（02 D12）。
 *
 * <p>业务以字符串为主的计数/标记场景（验证码、配额、黑名单、限流、缓存）统一使用
 * {@link StringRedisTemplate}，避免 JDK 序列化导致 Key 不可读；对象缓存由调用方显式 JSON 序列化。
 */
@Configuration
public class RedisConfig {

    @Bean
    public StringRedisTemplate stringRedisTemplate(RedisConnectionFactory connectionFactory) {
        StringRedisTemplate template = new StringRedisTemplate(connectionFactory);
        template.setDefaultSerializer(
                new org.springframework.data.redis.serializer.StringRedisSerializer(StandardCharsets.UTF_8));
        template.afterPropertiesSet();
        return template;
    }
}