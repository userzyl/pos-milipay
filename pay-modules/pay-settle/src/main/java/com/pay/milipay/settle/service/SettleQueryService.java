package com.pay.milipay.settle.service;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.pay.milipay.settle.entity.AccountBalancePO;
import com.pay.milipay.settle.entity.AccountFlowPO;
import com.pay.milipay.settle.entity.PayoutOrderPO;
import com.pay.milipay.settle.entity.SettleOrderPO;
import com.pay.milipay.settle.entity.VoucherPO;
import com.pay.milipay.settle.mapper.AccountBalanceMapper;
import com.pay.milipay.settle.mapper.AccountFlowMapper;
import com.pay.milipay.settle.mapper.PayoutOrderMapper;
import com.pay.milipay.settle.mapper.SettleOrderMapper;
import com.pay.milipay.settle.mapper.VoucherMapper;
import java.util.List;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

/** 结算域只读查询（P2-10 管理接口）。 */
@Service
@ConditionalOnProperty(prefix = "pay.settle", name = "enabled", havingValue = "true")
public class SettleQueryService {
    private final AccountBalanceMapper balanceMapper;
    private final AccountFlowMapper flowMapper;
    private final VoucherMapper voucherMapper;
    private final SettleOrderMapper settleMapper;
    private final PayoutOrderMapper payoutMapper;

    public SettleQueryService(AccountBalanceMapper balanceMapper, AccountFlowMapper flowMapper,
                              VoucherMapper voucherMapper, SettleOrderMapper settleMapper,
                              PayoutOrderMapper payoutMapper) {
        this.balanceMapper = balanceMapper;
        this.flowMapper = flowMapper;
        this.voucherMapper = voucherMapper;
        this.settleMapper = settleMapper;
        this.payoutMapper = payoutMapper;
    }

    public List<AccountBalancePO> balances(String tenantId) {
        QueryWrapper<AccountBalancePO> q = new QueryWrapper<AccountBalancePO>().orderByDesc("id");
        if (tenantId != null && !tenantId.isBlank()) q.eq("tenant_id", tenantId);
        return balanceMapper.selectList(q);
    }

    public List<AccountFlowPO> flows(String tenantId) {
        QueryWrapper<AccountFlowPO> q = new QueryWrapper<AccountFlowPO>().orderByDesc("id");
        if (tenantId != null && !tenantId.isBlank()) q.eq("tenant_id", tenantId);
        return flowMapper.selectList(q);
    }

    public List<VoucherPO> vouchers(String tenantId) {
        QueryWrapper<VoucherPO> q = new QueryWrapper<VoucherPO>().orderByDesc("id");
        if (tenantId != null && !tenantId.isBlank()) q.eq("tenant_id", tenantId);
        return voucherMapper.selectList(q);
    }

    public List<SettleOrderPO> settlements(String tenantId) {
        QueryWrapper<SettleOrderPO> q = new QueryWrapper<SettleOrderPO>().orderByDesc("id");
        if (tenantId != null && !tenantId.isBlank()) q.eq("tenant_id", tenantId);
        return settleMapper.selectList(q);
    }

    public List<PayoutOrderPO> payouts(String tenantId) {
        QueryWrapper<PayoutOrderPO> q = new QueryWrapper<PayoutOrderPO>().orderByDesc("id");
        if (tenantId != null && !tenantId.isBlank()) q.eq("tenant_id", tenantId);
        return payoutMapper.selectList(q);
    }
}
