package com.pay.milipay.identity.service;

import com.pay.milipay.contracts.identity.TenantLeaseStore;
import com.pay.milipay.contracts.identity.TokenVersionStore;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.stereotype.Component;

/**
 * 本地骨架：版本号与租户租约存在内存。P2-01 替换为数据库实现。
 */
@Component
public class InMemoryTokenState implements TokenVersionStore, TenantLeaseStore {

    private final Map<String, Integer> versions = new ConcurrentHashMap<>();
    private final Map<String, Boolean> leases = new ConcurrentHashMap<>();

    @Override
    public int currentVersion(String accountId) {
        return versions.getOrDefault(accountId, 0);
    }

    @Override
    public boolean active(String tenantId) {
        return leases.getOrDefault(tenantId, Boolean.TRUE);
    }

    public void bumpVersion(String accountId) {
        versions.merge(accountId, 1, Integer::sum);
    }

    public void setLease(String tenantId, boolean active) {
        leases.put(tenantId, active);
    }
}
