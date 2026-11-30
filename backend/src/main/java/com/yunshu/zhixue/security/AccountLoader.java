package com.yunshu.zhixue.security;

import java.util.Optional;

/**
 * 账号状态与权限装载扩展点（04 §2.8 X9：令牌不写角色/权限，按请求查库）。
 *
 * <p>由 <strong>modules/auth</strong> 提供实现（学员端查 {@code student}，
 * 管理端查 {@code admin_user} + {@code role} + {@code role_permission}）。
 * 过滤器通过 {@code ObjectProvider} 获取实现：未提供实现时不通过认证，
 * 保证骨架阶段可启动、业务实现后自动生效。
 */
public interface AccountLoader {

    /** 端标识，取值见 {@link SecurityConstants#AUD_PORTAL} / {@link SecurityConstants#AUD_ADMIN} */
    String aud();

    /**
     * 按账号主键装载登录主体。
     *
     * @return 账号不存在、已删除或已禁用时返回 {@link Optional#empty()}
     */
    Optional<LoginUser> load(Long accountId);
}