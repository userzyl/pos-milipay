package com.pay.milipay.govern.repository;

import com.pay.milipay.govern.repository.model.TenantDegradeLogPO;

/**
 * {@code tenant_degrade_log} 仓储。
 *
 * <p>只有写与查，<b>没有 update/delete</b>：第 3114 行要求升降档记录不可修改，
 * 接口层不提供入口比"提供但不让用"更可靠。</p>
 */
public interface TenantDegradeLogRepository {

    int insert(TenantDegradeLogPO po);

    /** 最近一条记录（用于当前档位与"为什么不降档"追溯）。 */
    TenantDegradeLogPO latest(String tenantId);

    java.util.List<TenantDegradeLogPO> history(String tenantId, int limit);
}
