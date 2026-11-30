package com.yunshu.zhixue.modules.system.dto;

/**
 * 图片上传响应（04 A-F01）：url 形如 /files/{bucket}/{yyyy/MM/dd}/{uuid}.{ext}。
 */
public record FileUploadResponse(String url) {
}
