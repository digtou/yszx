package com.yunshu.zhixue.support.log;

import com.yunshu.zhixue.security.CurrentUser;
import com.yunshu.zhixue.security.LoginUser;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.aspectj.lang.reflect.MethodSignature;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.core.DefaultParameterNameDiscoverer;
import org.springframework.core.ParameterNameDiscoverer;
import org.springframework.expression.Expression;
import org.springframework.expression.ExpressionParser;
import org.springframework.expression.spel.standard.SpelExpressionParser;
import org.springframework.expression.spel.support.StandardEvaluationContext;
import org.springframework.stereotype.Component;

import java.lang.reflect.Method;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * {@link OperationLog} 注解切面：方法成功返回后发布日志事件（04 §5.11）。
 *
 * <p>targetName 支持 SpEL（如 {@code #request.username}），表达式按方法缓存；
 * 异常抛出时不落库（业务失败不记操作日志）。
 */
@Slf4j
@Aspect
@Component
@RequiredArgsConstructor
public class OperationLogAspect {

    private final ApplicationEventPublisher eventPublisher;

    private final ExpressionParser parser = new SpelExpressionParser();
    private final ParameterNameDiscoverer nameDiscoverer = new DefaultParameterNameDiscoverer();
    private final Map<Method, Expression> expressionCache = new ConcurrentHashMap<>();

    @Around("@annotation(operationLog)")
    public Object around(ProceedingJoinPoint joinPoint, OperationLog operationLog) throws Throwable {
        Object result = joinPoint.proceed();
        try {
            LoginUser user = CurrentUser.find().orElse(null);
            Method method = ((MethodSignature) joinPoint.getSignature()).getMethod();
            String targetName = resolveTargetName(method, joinPoint.getArgs(), operationLog.targetName());
            eventPublisher.publishEvent(new OperationLogEvent(
                    user != null ? user.getId() : null,
                    user != null ? user.getAccount() : "system",
                    operationLog.value(),
                    operationLog.targetType(),
                    targetName,
                    IpContext.get()));
        } catch (Exception e) {
            log.warn("操作日志埋点失败: {}", e.getMessage());
        }
        return result;
    }

    /** SpEL 解析操作对象描述；空表达式取注解原值 */
    private String resolveTargetName(Method method, Object[] args, String template) {
        if (template == null || template.isBlank()) {
            return "";
        }
        if (!template.contains("#")) {
            return template;
        }
        try {
            Expression expression = expressionCache.computeIfAbsent(method, m -> parser.parseExpression(template));
            StandardEvaluationContext context = new StandardEvaluationContext();
            String[] names = nameDiscoverer.getParameterNames(method);
            if (names != null) {
                for (int i = 0; i < names.length; i++) {
                    context.setVariable(names[i], args[i]);
                }
            }
            Object value = expression.getValue(context);
            return value == null ? "" : String.valueOf(value);
        } catch (Exception e) {
            log.warn("操作日志 targetName SpEL 解析失败 template={}: {}", template, e.getMessage());
            return template;
        }
    }
}
