package com.yunshu.zhixue.support.log;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 操作日志埋点（04 §5.11）：标注在 Controller 写操作方法上，AOP 环绕、事务提交后异步落库。
 *
 * <p>登录/登出不经本注解（由认证服务显式发布事件）；日志清空（A-G04）在自身事务内留痕，也不加注解。
 */
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
public @interface OperationLog {

    /** 操作类型（action 取值）：新增/修改/删除/禁用启用/导出/其他 */
    String value();

    /** 操作对象类型（中文枚举，如 后台用户/角色/系统设置） */
    String targetType();

    /** 操作对象描述，支持 SpEL 表达式（如 {@code #request.username}、{@code #id}） */
    String targetName() default "";
}
