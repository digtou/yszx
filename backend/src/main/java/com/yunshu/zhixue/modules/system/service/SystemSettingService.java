package com.yunshu.zhixue.modules.system.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.yunshu.zhixue.modules.system.dto.SettingResponse;
import com.yunshu.zhixue.modules.system.dto.SettingSaveRequest;
import com.yunshu.zhixue.modules.system.entity.SystemSetting;
import com.yunshu.zhixue.modules.system.mapper.SystemSettingMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 系统设置服务（04 A-T01~A-T03）：key-value 读写，空白字符串统一存 NULL（清空语义）。
 */
@Service
@RequiredArgsConstructor
public class SystemSettingService {

    /** site_name 兜底常量（04 A-T01 / A-T03） */
    public static final String DEFAULT_SITE_NAME = "云枢智学";

    public static final String KEY_SITE_NAME = "site_name";
    public static final String KEY_SITE_DESCRIPTION = "site_description";
    public static final String KEY_LOGO_URL = "logo_url";
    public static final String KEY_DEFAULT_AVATAR = "default_avatar";

    private final SystemSettingMapper settingMapper;

    /** 读取设置（A-T01）：siteName 空回填常量，其余空值按 null 返回 */
    public SettingResponse get() {
        Map<String, String> values = loadValues();
        return new SettingResponse(
                orDefaultSiteName(values.get(KEY_SITE_NAME)),
                blankToNull(values.get(KEY_SITE_DESCRIPTION)),
                blankToNull(values.get(KEY_LOGO_URL)),
                blankToNull(values.get(KEY_DEFAULT_AVATAR)));
    }

    /** 保存设置（A-T02）：按 config_key upsert，返回保存后最新配置 */
    @Transactional
    public SettingResponse save(SettingSaveRequest request) {
        upsert(KEY_SITE_NAME, request.siteName(), "平台名称");
        upsert(KEY_SITE_DESCRIPTION, request.siteDescription(), "平台描述");
        upsert(KEY_LOGO_URL, request.logoUrl(), "平台 Logo URL");
        upsert(KEY_DEFAULT_AVATAR, request.defaultAvatar(), "默认头像 URL");
        return get();
    }

    /** 恢复默认设置（A-T03）：site_name 重置为常量，其余置 NULL */
    @Transactional
    public SettingResponse reset() {
        upsert(KEY_SITE_NAME, DEFAULT_SITE_NAME, "平台名称");
        upsert(KEY_SITE_DESCRIPTION, null, "平台描述");
        upsert(KEY_LOGO_URL, null, "平台 Logo URL");
        upsert(KEY_DEFAULT_AVATAR, null, "默认头像 URL");
        return get();
    }

    /** 默认头像 URL（用户详情头像取值，A-M08） */
    public String defaultAvatarOrNull() {
        return loadValues().get(KEY_DEFAULT_AVATAR);
    }

    // ---------- 私有辅助 ----------

    private Map<String, String> loadValues() {
        List<SystemSetting> rows = settingMapper.selectList(Wrappers.emptyWrapper());
        Map<String, String> values = new HashMap<>();
        for (SystemSetting row : rows) {
            values.put(row.getConfigKey(), blankToNull(row.getConfigValue()));
        }
        return values;
    }

    /** upsert；空值统一存 NULL（清空语义，A-T02） */
    private void upsert(String key, String value, String remark) {
        String normalized = blankToNull(value);
        SystemSetting row = settingMapper.selectOne(Wrappers.<SystemSetting>lambdaQuery()
                .eq(SystemSetting::getConfigKey, key).last("LIMIT 1"));
        if (row == null) {
            row = new SystemSetting();
            row.setConfigKey(key);
            row.setConfigValue(normalized);
            row.setRemark(remark);
            settingMapper.insert(row);
        } else {
            // 显式 set 以支持写入 NULL（updateById 默认忽略 null 字段，无法清空）
            settingMapper.update(null, Wrappers.<SystemSetting>lambdaUpdate()
                    .eq(SystemSetting::getConfigKey, key)
                    .set(SystemSetting::getConfigValue, normalized));
        }
    }

    private String blankToNull(String value) {
        return (value == null || value.isBlank()) ? null : value.trim();
    }

    private String orDefaultSiteName(String value) {
        String normalized = blankToNull(value);
        return normalized == null ? DEFAULT_SITE_NAME : normalized;
    }
}
