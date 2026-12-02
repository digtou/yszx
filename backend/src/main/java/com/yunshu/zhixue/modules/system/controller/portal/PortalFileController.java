package com.yunshu.zhixue.modules.system.controller.portal;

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
 * 学员端文件接口（04 §4.8 P-M05，登录即可）。
 *
 * <p>头像上传与 A-F01 图片上传同一校验与存储通道（魔数 JPG/PNG、≤5MB、≤1024×1024）；
 * 「自动裁剪 200×200」由前端 canvas 完成后上传，服务端不裁剪。
 * 落库（P-M02 avatar 字段）仅允许本接口返回的 `/files/**` 站内直链。
 */
@RestController
@RequestMapping("/api/portal/v1/files")
@RequiredArgsConstructor
public class PortalFileController {

    private final StorageService storageService;

    /** P-M05 上传头像（multipart 字段 file） */
    @PostMapping("/avatar")
    public ApiResponse<FileUploadResponse> uploadAvatar(@RequestParam("file") MultipartFile file) {
        return ApiResponse.ok(new FileUploadResponse(storageService.uploadImage(file)));
    }
}
