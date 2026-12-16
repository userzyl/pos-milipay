package com.pay.milipay.isolation.security;

/** 只看模式（VIEW_AS）会话状态内部契约：实现归身份域，接入层只依赖本接口。 */
public interface ViewAsStore {
    void enter(String sessionId, String targetTenantId);

    void exit(String sessionId);

    boolean active(String sessionId);

    String target(String sessionId);
}
