package com.pay.milipay.identity.service;

import com.pay.milipay.isolation.security.ViewAsStore;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.stereotype.Component;

/**
 * 只看模式（VIEW_AS）状态：sessionId → 目标租户。
 *
 * <p>P2-01 用进程内状态实现；多实例部署前必须迁到 Redis/DB，否则会话跨节点失效。
 * 只有平台运营令牌可进入；写操作由 AuthGuardFilter 统一拒绝。</p>
 */
@Component
public class ViewAsState implements ViewAsStore {

    private final Map<String, String> targets = new ConcurrentHashMap<>();

    public void enter(String sessionId, String targetTenantId) {
        targets.put(sessionId, targetTenantId);
    }

    public void exit(String sessionId) {
        targets.remove(sessionId);
    }

    public boolean active(String sessionId) {
        return sessionId != null && targets.containsKey(sessionId);
    }

    public String target(String sessionId) {
        return sessionId == null ? null : targets.get(sessionId);
    }
}
