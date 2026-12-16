package com.pay.milipay.settle.service.impl;

import com.pay.milipay.settle.repository.Query;
import com.pay.milipay.settle.service.*;
import com.pay.milipay.settle.repository.model.AccountBalancePO;
import com.pay.milipay.settle.repository.model.AccountFlowPO;
import com.pay.milipay.settle.repository.model.PayoutOrderPO;
import com.pay.milipay.settle.repository.model.SettleOrderPO;
import com.pay.milipay.settle.repository.model.VoucherPO;
import com.pay.milipay.settle.repository.AccountBalanceRepository;
import com.pay.milipay.settle.repository.AccountFlowRepository;
import com.pay.milipay.settle.repository.PayoutOrderRepository;
import com.pay.milipay.settle.repository.SettleOrderRepository;
import com.pay.milipay.settle.repository.VoucherRepository;
import com.pay.milipay.common.error.BizException;
import com.pay.milipay.common.error.CommonErrorCode;
import java.util.List;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

/** 结算域只读查询（P2-10 管理接口）。 */
@Service
@ConditionalOnProperty(prefix = "pay.settle", name = "enabled", havingValue = "true")
public class SettleQueryServiceImpl implements SettleQueryService {
    private final AccountBalanceRepository balanceMapper;
    private final AccountFlowRepository flowMapper;
    private final VoucherRepository voucherMapper;
    private final SettleOrderRepository settleMapper;
    private final PayoutOrderRepository payoutMapper;

    public SettleQueryServiceImpl(AccountBalanceRepository balanceMapper, AccountFlowRepository flowMapper,
                              VoucherRepository voucherMapper, SettleOrderRepository settleMapper,
                              PayoutOrderRepository payoutMapper) {
        this.balanceMapper = balanceMapper;
        this.flowMapper = flowMapper;
        this.voucherMapper = voucherMapper;
        this.settleMapper = settleMapper;
        this.payoutMapper = payoutMapper;
    }

    public List<AccountBalancePO> balances(String tenantId) {
        Query<AccountBalancePO> q = new Query<AccountBalancePO>().orderByDesc("id");
        if (tenantId != null && !tenantId.isBlank()) q.eq("tenant_id", tenantId);
        return balanceMapper.selectList(q);
    }

    public List<AccountFlowPO> flows(String tenantId) {
        Query<AccountFlowPO> q = new Query<AccountFlowPO>().orderByDesc("id");
        if (tenantId != null && !tenantId.isBlank()) q.eq("tenant_id", tenantId);
        return flowMapper.selectList(q);
    }

    public List<VoucherPO> vouchers(String tenantId) {
        Query<VoucherPO> q = new Query<VoucherPO>().orderByDesc("id");
        if (tenantId != null && !tenantId.isBlank()) q.eq("tenant_id", tenantId);
        return voucherMapper.selectList(q);
    }

    public List<SettleOrderPO> settlements(String tenantId) {
        // B3B-P3-7：租户为空必须拒绝，禁止退化为跨租户全量。
        requireTenant(tenantId);
        return settleMapper.selectList(new Query<SettleOrderPO>().eq("tenant_id", tenantId)
                .orderByDesc("id"));
    }

    /** 平台运营跨租户结算单列表；仅管理端调用。 */
    public List<SettleOrderPO> settlementsAll() {
        return settleMapper.selectList(new Query<SettleOrderPO>().orderByDesc("id"));
    }

    private static void requireTenant(String tenantId) {
        if (tenantId == null || tenantId.isBlank()) {
            throw new BizException(CommonErrorCode.PARAM_MISSING, "缺少租户，拒绝跨租户查询");
        }
    }

    /** 结算单过滤查询；导出硬上限 10000。 */
    public List<SettleOrderPO> settlements(String tenantId, String status, String period, int limit) {
        Query<SettleOrderPO> q = new Query<SettleOrderPO>().orderByDesc("id");
        if (tenantId != null && !tenantId.isBlank()) q.eq("tenant_id", tenantId);
        if (status != null && !status.isBlank()) q.eq("status", status);
        if (period != null && !period.isBlank()) q.eq("period", period);
        q.last("LIMIT " + Math.max(1, Math.min(limit, 10000)));
        return settleMapper.selectList(q);
    }

    public long pendingSettleFen(String tenantId) {
        // B4A-P3-6：空 tenant 拒绝，禁止跨租户汇总。
        requireTenant(tenantId);
        return settleMapper.selectList(new Query<SettleOrderPO>().eq("tenant_id", tenantId))
                .stream().filter(s -> !"PAID".equals(s.status))
                .mapToLong(s -> s.net == null ? 0 : s.net).sum();
    }

    public List<PayoutOrderPO> payouts(String tenantId) {
        Query<PayoutOrderPO> q = new Query<PayoutOrderPO>().orderByDesc("id");
        if (tenantId != null && !tenantId.isBlank()) q.eq("tenant_id", tenantId);
        return payoutMapper.selectList(q);
    }
}
