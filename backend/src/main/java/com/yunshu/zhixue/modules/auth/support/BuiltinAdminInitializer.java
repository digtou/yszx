package com.yunshu.zhixue.modules.auth.support;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.yunshu.zhixue.modules.system.entity.AdminUser;
import com.yunshu.zhixue.modules.system.mapper.AdminUserMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

/**
 * 内置超级管理员初始化（04 Q9 / 03 §9-5）：部署时按 app.default-password
 * 将 schema.sql 种子中的占位哈希重置为 BCrypt；已初始化过则不覆盖。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class BuiltinAdminInitializer {

    /** schema.sql 6.6 占位哈希（非法 BCrypt，未初始化标记） */
    private static final String PLACEHOLDER_HASH = "__PLACEHOLDER_NOT_INITIALIZED__";

    private final AdminUserMapper adminUserMapper;
    private final PasswordEncoder passwordEncoder;

    @Value("${app.default-password:}")
    private String defaultPassword;

    @EventListener(ApplicationReadyEvent.class)
    public void initBuiltinAdmin() {
        if (defaultPassword == null || defaultPassword.isBlank()) {
            log.warn("app.default-password 未配置，内置超管保持占位哈希、无法登录");
            return;
        }
        AdminUser admin = adminUserMapper.selectOne(Wrappers.<AdminUser>lambdaQuery()
                .eq(AdminUser::getIsBuiltin, 1).last("LIMIT 1"));
        if (admin == null) {
            log.warn("未找到内置超管账号，跳过初始化");
            return;
        }
        if (PLACEHOLDER_HASH.equals(admin.getPasswordHash())) {
            admin.setPasswordHash(passwordEncoder.encode(defaultPassword));
            adminUserMapper.updateById(admin);
            log.info("内置超管初始密码已按 app.default-password 写入（username={}）", admin.getUsername());
        }
    }
}
