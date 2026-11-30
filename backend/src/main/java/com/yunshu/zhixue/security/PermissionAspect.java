package com.yunshu.zhixue.security;

import com.yunshu.zhixue.common.exception.BizException;
import com.yunshu.zhixue.common.exception.ErrorCode;
import org.aspectj.lang.annotation.Aspect;
import org.aspectj.lang.annotation.Before;
import org.springframework.stereotype.Component;

import java.util.Arrays;

/**
 * {@link RequirePermission} 切面实现（04 §2.8）。
 *
 * <p>权限码来自每次请求由过滤器装载的 {@link LoginUser}，因此账号禁用与权限变更即时生效。
 */
@Aspect
@Component
public class PermissionAspect {

    @Before("@annotation(requirePermission) || @within(requirePermission)")
    public void check(RequirePermission requirePermission) {
        LoginUser loginUser = CurrentUser.find()
                .orElseThrow(() -> BizException.of(ErrorCode.UNAUTHORIZED));
        if (loginUser.isSuperAdmin()) {
            return;
        }
        String[] codes = requirePermission.value();
        boolean allowed = requirePermission.requireAll()
                ? Arrays.stream(codes).allMatch(loginUser::hasPermission)
                : Arrays.stream(codes).anyMatch(loginUser::hasPermission);
        if (!allowed) {
            throw BizException.of(ErrorCode.FORBIDDEN);
        }
    }
}