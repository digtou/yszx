package com.yunshu.zhixue.modules.system.service;

import com.yunshu.zhixue.common.exception.BizException;
import com.yunshu.zhixue.common.exception.ErrorCode;
import com.yunshu.zhixue.config.StorageProperties;
import io.minio.BucketExistsArgs;
import io.minio.MakeBucketArgs;
import io.minio.MinioClient;
import io.minio.PutObjectArgs;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.InputStream;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

/**
 * 对象存储服务（02 D8 S3 兼容 / 04 §2.10）：图片软校验后上传 MinIO，按天分目录、服务端生成文件名。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class StorageService {

    /** 图片大小上限 5MB（04 §2.10） */
    private static final long MAX_IMAGE_SIZE = 5L * 1024 * 1024;
    /** 宽高上限 1024（软校验，不裁剪） */
    private static final int MAX_IMAGE_DIMENSION = 1024;
    /** 按魔数判定的允许图片类型 */
    private static final Set<String> ALLOWED_TYPES = Set.of("jpg", "png");

    private final StorageProperties storageProperties;

    private volatile MinioClient minioClient;

    /**
     * 上传图片并返回直链（A-F01）。
     * 校验：魔数 JPG/PNG + ≤5MB + 宽高 ≤1024×1024，不符返回 10008。
     */
    public String uploadImage(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw BizException.of(ErrorCode.FILE_INVALID, "上传文件为空");
        }
        if (file.getSize() > MAX_IMAGE_SIZE) {
            throw BizException.of(ErrorCode.FILE_INVALID, "图片大小不能超过 5MB");
        }
        String extension = detectImageType(file);
        if (extension == null) {
            throw BizException.of(ErrorCode.FILE_INVALID, "仅支持 JPG/PNG 图片");
        }
        try (InputStream in = file.getInputStream()) {
            BufferedImage image = ImageIO.read(in);
            if (image == null) {
                throw BizException.of(ErrorCode.FILE_INVALID, "图片内容无法识别");
            }
            if (image.getWidth() > MAX_IMAGE_DIMENSION || image.getHeight() > MAX_IMAGE_DIMENSION) {
                throw BizException.of(ErrorCode.FILE_INVALID, "图片宽高不能超过 1024×1024");
            }
        } catch (BizException e) {
            throw e;
        } catch (Exception e) {
            log.warn("图片读取失败: {}", e.getMessage());
            throw BizException.of(ErrorCode.FILE_INVALID, "图片内容无法识别");
        }

        String objectKey = LocalDate.now().format(DateTimeFormatter.ofPattern("yyyy/MM/dd"))
                + "/" + UUID.randomUUID().toString().replace("-", "") + "." + extension;
        String bucket = storageProperties.getBucket();
        try {
            ensureBucket(bucket);
            try (InputStream in = file.getInputStream()) {
                client().putObject(PutObjectArgs.builder()
                        .bucket(bucket)
                        .object(objectKey)
                        .stream(in, file.getSize(), -1)
                        .contentType(extension.equals("png") ? "image/png" : "image/jpeg")
                        .build());
            }
        } catch (Exception e) {
            log.error("对象存储上传失败 bucket={} key={}: {}", bucket, objectKey, e.getMessage());
            throw BizException.of(ErrorCode.INTERNAL_ERROR, "文件上传失败，请稍后重试");
        }
        // 直链含桶名段，由网关/开发代理转发 MinIO（04 §2.10）
        return storageProperties.getPublicUrlPrefix() + "/" + bucket + "/" + objectKey;
    }

    /** 按文件头魔数判定类型（不信任扩展名），返回小写扩展名或 null */
    private String detectImageType(MultipartFile file) {
        byte[] head;
        try (InputStream in = file.getInputStream()) {
            head = in.readNBytes(8);
        } catch (Exception e) {
            return null;
        }
        if (head.length >= 3 && (head[0] & 0xFF) == 0xFF && (head[1] & 0xFF) == 0xD8 && (head[2] & 0xFF) == 0xFF) {
            return "jpg";
        }
        if (head.length >= 4 && (head[0] & 0xFF) == 0x89 && head[1] == 'P' && head[2] == 'N' && head[3] == 'G') {
            return "png";
        }
        return null;
    }

    /** 首次使用时建桶（README 待接入点 4）；直链下载语义要求对象匿名可读（仅 GET，不允许列举） */
    private void ensureBucket(String bucket) throws Exception {
        boolean exists = client().bucketExists(BucketExistsArgs.builder().bucket(bucket).build());
        if (!exists) {
            client().makeBucket(MakeBucketArgs.builder().bucket(bucket).build());
            log.info("对象存储桶已创建 bucket={}", bucket);
        }
        String policy = "{\"Version\":\"2012-10-17\",\"Statement\":[{\"Effect\":\"Allow\","
                + "\"Principal\":{\"AWS\":[\"*\"]},\"Action\":[\"s3:GetObject\"],"
                + "\"Resource\":[\"arn:aws:s3:::" + bucket + "/*\"]}]}";
        client().setBucketPolicy(io.minio.SetBucketPolicyArgs.builder()
                .bucket(bucket).config(policy).build());
    }

    private MinioClient client() {
        if (minioClient == null) {
            synchronized (this) {
                if (minioClient == null) {
                    minioClient = MinioClient.builder()
                            .endpoint(storageProperties.getEndpoint())
                            .credentials(storageProperties.getAccessKey(), storageProperties.getSecretKey())
                            .build();
                }
            }
        }
        return minioClient;
    }

    /** 供控制器回显扩展名提示（保留工具方法语义） */
    static String normalizeExtension(String name) {
        int dot = name == null ? -1 : name.lastIndexOf('.');
        return dot < 0 ? "" : name.substring(dot + 1).toLowerCase(Locale.ROOT);
    }
}
