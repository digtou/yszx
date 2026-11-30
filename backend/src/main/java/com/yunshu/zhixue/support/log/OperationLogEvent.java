package com.yunshu.zhixue.support.log;

/**
 * 操作日志事件（事务提交后由监听器异步落库，失败仅记日志不影响主流程）。
 *
 * @param userId     操作人 id（登录/登出场景为登录账号 id）
 * @param username   操作人用户名快照
 * @param action     操作类型：登录/登出/新增/修改/删除/禁用启用/导出/其他
 * @param targetType 操作对象类型（中文枚举）
 * @param targetName 操作对象描述
 * @param ip         请求 IP
 */
public record OperationLogEvent(Long userId, String username, String action,
                                String targetType, String targetName, String ip) {
}
