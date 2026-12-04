package com.pay.milipay.settle.service;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.pay.milipay.common.error.BizException;
import com.pay.milipay.common.error.CommonErrorCode;
import com.pay.milipay.settle.entity.ProfitBillPO;
import com.pay.milipay.settle.entity.ProfitOrderPO;
import com.pay.milipay.settle.mapper.ProfitBillMapper;
import com.pay.milipay.settle.mapper.ProfitOrderMapper;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

/**
 * 分润与发放（P2-10）：金额=基数×比例，四舍五入；未确认不可发放；发放一次一行，
 * 失败可重试，不自动打款。
 */
@Service
@ConditionalOnProperty(prefix = "pay.settle", name = "enabled", havingValue = "true")
public class ProfitService {

    private final ProfitOrderMapper orderMapper;
    private final ProfitBillMapper billMapper;

    public ProfitService(ProfitOrderMapper orderMapper, ProfitBillMapper billMapper) {
        this.orderMapper = orderMapper;
        this.billMapper = billMapper;
    }

    public ProfitOrderPO calculate(String tenantId, String period, String spNo, int level,
                                   long baseAmount, int rateBp, String ruleVersion) {
        if (baseAmount <= 0 || rateBp < 0 || rateBp > 10000) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        ProfitOrderPO po = new ProfitOrderPO();
        po.profitNo = "PF" + System.currentTimeMillis() + UUID.randomUUID().toString().substring(0, 4);
        po.tenantId = tenantId;
        po.period = period;
        po.spNo = spNo;
        po.agentLevel = level;
        po.baseAmount = baseAmount;
        po.rateBp = rateBp;
        po.amount = (baseAmount * rateBp + 5000) / 10000;
        po.ruleVersion = ruleVersion;
        po.sumCheck = 1;
        po.status = "CALCULATED";
        orderMapper.insert(po);
        return po;
    }

    public ProfitOrderPO confirm(String tenantId, String profitNo, String confirmedBy) {
        ProfitOrderPO po = require(tenantId, profitNo);
        if (!"CALCULATED".equals(po.status)) {
            throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION);
        }
        po.status = "CONFIRMED";
        po.confirmedBy = confirmedBy;
        po.confirmedAt = LocalDateTime.now();
        orderMapper.updateById(po);
        return po;
    }

    public ProfitBillPO createBill(String tenantId, String profitNo, String payChannel) {
        ProfitOrderPO po = require(tenantId, profitNo);
        if (!"CONFIRMED".equals(po.status)) {
            throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION, "分润未确认");
        }
        ProfitBillPO bill = new ProfitBillPO();
        bill.billNo = "PB" + System.currentTimeMillis() + UUID.randomUUID().toString().substring(0, 4);
        bill.profitNo = profitNo;
        bill.tenantId = tenantId;
        bill.amount = po.amount;
        bill.payChannel = payChannel == null ? "BALANCE" : payChannel;
        bill.status = "PENDING";
        billMapper.insert(bill);
        return bill;
    }

    public ProfitBillPO markPaid(String tenantId, String billNo, String voucherNo) {
        ProfitBillPO bill = billMapper.selectOne(new QueryWrapper<ProfitBillPO>()
                .eq("tenant_id", tenantId).eq("bill_no", billNo).last("LIMIT 1"));
        if (bill == null) {
            throw new BizException(CommonErrorCode.RESOURCE_NOT_FOUND);
        }
        bill.status = "PAID";
        bill.paidAt = LocalDateTime.now();
        bill.voucherNo = voucherNo;
        billMapper.updateById(bill);
        return bill;
    }

    public List<ProfitOrderPO> list(String tenantId) {
        QueryWrapper<ProfitOrderPO> q = new QueryWrapper<ProfitOrderPO>().orderByDesc("id");
        if (tenantId != null && !tenantId.isBlank()) q.eq("tenant_id", tenantId);
        return orderMapper.selectList(q);
    }

    private ProfitOrderPO require(String tenantId, String profitNo) {
        ProfitOrderPO po = orderMapper.selectOne(new QueryWrapper<ProfitOrderPO>()
                .eq("tenant_id", tenantId).eq("profit_no", profitNo).last("LIMIT 1"));
        if (po == null) throw new BizException(CommonErrorCode.RESOURCE_NOT_FOUND);
        return po;
    }
}
