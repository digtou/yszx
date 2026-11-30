package com.yunshu.zhixue.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * 对象存储配置（02 D8：S3 兼容协议，本期自建 MinIO）。
 *
 * <p>代码只依赖 S3 兼容语义，切换云 OSS/COS 仅需改配置与实现，不改业务代码。
 */
@Data
@ConfigurationProperties(prefix = "app.storage")
public class StorageProperties {

    /** S3 端点，如 http://127.0.0.1:9000 */
    private String endpoint;
    /** 访问密钥（环境变量 APP_STORAGE_ACCESS_KEY） */
    private String accessKey;
    /** 私密密钥（环境变量 APP_STORAGE_SECRET_KEY） */
    private String secretKey;
    /** 业务桶名，默认 yszx */
    private String bucket = "yszx";
    /** 对外直链前缀，浏览器访问形如 /files/{bucket}/...（04 §2.10） */
    private String publicUrlPrefix = "/files";
}