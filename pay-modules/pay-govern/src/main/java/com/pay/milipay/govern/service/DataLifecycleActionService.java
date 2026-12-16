package com.pay.milipay.govern.service;

public interface DataLifecycleActionService {

    public int archive(String tenantId);
    public int cleanup(String tenantId);
    public void assertDestroyApproved(String tenantId);
    public int destroy(String tenantId);
}
