package com.yunshu.zhixue.support.log;

import com.yunshu.zhixue.modules.system.entity.OperationLog;
import com.yunshu.zhixue.modules.system.mapper.OperationLogMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * 操作日志落库监听器（04 §5.11：事务提交后异步写入，失败仅记日志不影响主流程）。
 *
 * <p>登录/登出无外层事务，fallbackExecution 保证事件仍被消费。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class OperationLogListener {

    private final OperationLogMapper operationLogMapper;

    @Async
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void onOperationLog(OperationLogEvent event) {
        try {
            OperationLog row = new OperationLog();
            row.setUserId(event.userId() == null ? 0L : event.userId());
            row.setUsername(event.username() == null ? "" : event.username());
            row.setAction(event.action());
            row.setTargetType(event.targetType());
            row.setTargetName(event.targetName() == null ? "" : event.targetName());
            row.setIp(event.ip() == null ? "" : event.ip());
            operationLogMapper.insert(row);
        } catch (Exception e) {
            log.error("操作日志落库失败 action={} target={}: {}", event.action(), event.targetName(), e.getMessage());
        }
    }
}
