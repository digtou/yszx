package com.yunshu.zhixue.security;

import com.yunshu.zhixue.common.exception.BizException;
import com.yunshu.zhixue.common.exception.ErrorCode;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.Optional;

/**
 * 当前登录用户上下文读取工具。
 */
public final class CurrentUser {

    private CurrentUser() {
    }

    public static Optional<LoginUser> find() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !authentication.isAuthenticated()) {
            return Optional.empty();
        }
        Object principal = authentication.getPrincipal();
        return principal instanceof LoginUser loginUser ? Optional.of(loginUser) : Optional.empty();
    }

    /** 取当前用户，未登录抛 10001 */
    public static LoginUser require() {
        return find().orElseThrow(() -> BizException.of(ErrorCode.UNAUTHORIZED));
    }

    public static Long requireId() {
        return require().getId();
    }
}