package com.yunshu.zhixue.modules.student.dto;

import jakarta.validation.constraints.NotBlank;

/**
 * 修改资料入参（04 P-M02）。
 *
 * <p>全量提交语义（与个人中心表单一致）：`email`/`avatar`/`preferredSubjectId`
 * 传 null 或空串即清空写 NULL（MySQL 唯一索引允许多行邮箱 NULL）；
 * `gender` 缺省保留原值（非 null 时须 0/1/2）。昵称去首尾空格后 1~20 字符（服务端校验）。
 *
 * @param gender 0 保密 / 1 男 / 2 女
 */
public record ProfileUpdateRequest(

        @NotBlank(message = "用户名不能为空")
        String nickname,

        String email,

        Integer gender,

        Long preferredSubjectId,

        String avatar
) {
}
