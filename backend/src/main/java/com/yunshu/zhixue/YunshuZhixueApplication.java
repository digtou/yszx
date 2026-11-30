package com.yunshu.zhixue;

import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableAsync;

/**
 * 云枢智学后端启动类。
 *
 * <p>模块化单体：领域模块统一置于 {@code modules} 包下，按业务领域分包、包内分层，
 * 模块间单向依赖（02 §3.2 依赖规则）。
 */
@SpringBootApplication
@MapperScan("com.yunshu.zhixue.modules.**.mapper")
@EnableAsync // 操作日志异步落库（04 §5.11）
public class YunshuZhixueApplication {

    public static void main(String[] args) {
        SpringApplication.run(YunshuZhixueApplication.class, args);
    }
}