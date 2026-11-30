package com.yunshu.zhixue.security;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 管理端权限点校验（04 §2.8）。
 *
 * <p>用于 Controller 方法或类上，默认 OR 语义（满足任一权限码即放行）；
 * 超管直接放行。权限码取值见 04 附录 A（9 组 33 项）。
 */
@Documented
@Target({ElementType.METHOD, ElementType.TYPE})
@Retention(RetentionPolicy.RUNTIME)
public @interface RequirePermission {

    /** 权限码，如 {@code question:view} */
    String[] value();

    /** true = 必须同时具备全部权限；false（默认）= 具备任一即可 */
    boolean requireAll() default false;
}