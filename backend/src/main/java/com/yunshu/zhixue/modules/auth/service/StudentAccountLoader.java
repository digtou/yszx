package com.yunshu.zhixue.modules.auth.service;

import com.yunshu.zhixue.modules.student.entity.Student;
import com.yunshu.zhixue.modules.student.mapper.StudentMapper;
import com.yunshu.zhixue.security.AccountLoader;
import com.yunshu.zhixue.security.LoginUser;
import com.yunshu.zhixue.security.SecurityConstants;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.Optional;

/**
 * 学员端账号装载（04 §2.8 X9）：按 student.id 回查状态。
 *
 * <p>账号已删除或禁用时返回空 → 不建立认证上下文（学员端登录接口返回 20005）。
 * 与 {@link AdminAccountLoader} 同模式：认证模块按 AccountLoader 契约直读账号表。
 */
@Component
@RequiredArgsConstructor
public class StudentAccountLoader implements AccountLoader {

    private final StudentMapper studentMapper;

    @Override
    public String aud() {
        return SecurityConstants.AUD_PORTAL;
    }

    @Override
    public Optional<LoginUser> load(Long accountId) {
        Student student = studentMapper.selectById(accountId);
        if (student == null || student.getStatus() == null || student.getStatus() != 1) {
            return Optional.empty();
        }
        return Optional.of(LoginUser.builder()
                .id(student.getId())
                .account(student.getMobile())
                .aud(SecurityConstants.AUD_PORTAL)
                .build());
    }
}
