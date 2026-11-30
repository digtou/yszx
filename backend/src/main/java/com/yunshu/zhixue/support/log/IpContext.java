package com.yunshu.zhixue.support.log;

/**
 * 请求 IP 线程上下文（04 §5.11：IP 由过滤器写入 ThreadLocal 供切面读取）。
 */
public final class IpContext {

    private static final ThreadLocal<String> HOLDER = new ThreadLocal<>();

    private IpContext() {
    }

    public static void set(String ip) {
        HOLDER.set(ip);
    }

    public static String get() {
        return HOLDER.get();
    }

    public static void clear() {
        HOLDER.remove();
    }
}
