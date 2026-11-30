package com.yunshu.zhixue.modules.system.dto;

/**
 * 重置密码响应（04 A-M07）：回传明文默认密码一次，不落库、不可再查。
 */
public record ResetPasswordResponse(String defaultPassword) {
}
