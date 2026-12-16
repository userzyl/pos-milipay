package com.pay.milipay.govern.service;

public interface DataLifecycleGuardService {

    public void assertArchiveAllowed(String tenantId);
    public void assertDestroyAllowed(String tenantId);
    public void assertCleanupAllowed(String tenantId);
    public void assertArchiveAllowed(String tenantId, String mchNo);
    public void assertDestroyAllowed(String tenantId, String mchNo);
    public void assertCleanupAllowed(String tenantId, String mchNo);
}
