package com.pay.milipay.settle.service;

import com.pay.milipay.settle.repository.model.AccountBalancePO;
import com.pay.milipay.settle.repository.model.AccountFlowPO;
import com.pay.milipay.settle.repository.model.PayoutOrderPO;
import com.pay.milipay.settle.repository.model.SettleOrderPO;
import com.pay.milipay.settle.repository.model.VoucherPO;
import java.util.List;

public interface SettleQueryService {

    public List<AccountBalancePO> balances(String tenantId);
    public List<AccountFlowPO> flows(String tenantId);
    public List<VoucherPO> vouchers(String tenantId);
    public List<SettleOrderPO> settlements(String tenantId);
    public List<SettleOrderPO> settlementsAll();
    public List<SettleOrderPO> settlements(String tenantId, String status, String period, int limit);
    public long pendingSettleFen(String tenantId);
    public List<PayoutOrderPO> payouts(String tenantId);
}
