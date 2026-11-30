package com.yunshu.zhixue.config;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Configuration;

/**
 * 对象存储配置注册（与 {@link StorageProperties} 同包，遵循 @ConfigurationProperties 显式注册约定）。
 */
@Configuration
@EnableConfigurationProperties(StorageProperties.class)
public class StorageConfig {
}
