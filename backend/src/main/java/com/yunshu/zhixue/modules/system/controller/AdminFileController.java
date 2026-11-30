package com.yunshu.zhixue.modules.system.controller;

import com.yunshu.zhixue.common.response.ApiResponse;
import com.yunshu.zhixue.modules.system.dto.FileUploadResponse;
import com.yunshu.zhixue.modules.system.service.StorageService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/**
 * 文件接口（04 §5.13 A-F01）：图片上传（Logo/默认头像），登录即可、无独立权限码；
 * 保存动作仍由 A-T02 的 system:setting 把关。
 */
@RestController
@RequestMapping("/api/admin/v1/files")
@RequiredArgsConstructor
public class AdminFileController {

    private final StorageService storageService;

    /** A-F01 上传图片（JPG/PNG、≤5MB、宽高 ≤1024×1024，软校验） */
    @PostMapping("/image")
    public ApiResponse<FileUploadResponse> uploadImage(@RequestParam("file") MultipartFile file) {
        return ApiResponse.ok(new FileUploadResponse(storageService.uploadImage(file)));
    }
}
