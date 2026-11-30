package com.yunshu.zhixue.support;

import com.yunshu.zhixue.common.response.ApiResponse;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 基础设施连通性自检（仅骨架阶段使用，无需登录）。
 *
 * <p>用于验证 MySQL / Redis 配置正确，业务接口落地后可保留或移除。
 */
@RestController
public class HealthController {

    private final JdbcTemplate jdbcTemplate;
    private final StringRedisTemplate redisTemplate;

    public HealthController(JdbcTemplate jdbcTemplate, StringRedisTemplate redisTemplate) {
        this.jdbcTemplate = jdbcTemplate;
        this.redisTemplate = redisTemplate;
    }

    @GetMapping({"/api/portal/v1/health", "/api/admin/v1/health"})
    public ApiResponse<Map<String, Object>> health() {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("status", "UP");
        data.put("time", OffsetDateTime.now(ZoneOffset.UTC).toString());
        data.put("mysql", probe(() -> jdbcTemplate.queryForObject("SELECT 1", Integer.class) == 1));
        data.put("redis", probe(() -> {
            redisTemplate.opsForValue().set("health:probe", "1");
            return "1".equals(redisTemplate.opsForValue().get("health:probe"));
        }));
        return ApiResponse.ok(data);
    }

    private boolean probe(java.util.function.BooleanSupplier supplier) {
        try {
            return supplier.getAsBoolean();
        } catch (RuntimeException e) {
            return false;
        }
    }
}