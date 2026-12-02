package com.yunshu.zhixue.modules.auth.dto;

/**
 * 发送短信验证码响应（04 P-A01）。
 *
 * @param expireSeconds 验证码有效期（秒，300）
 * @param devCode       验证码明文——仅 dev profile 返回（便于无短信通道联调），生产恒为 null
 */
public record SmsCodeResponse(int expireSeconds, String devCode) {
}
