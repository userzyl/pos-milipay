package com.pay.milipay.settle.service;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.pay.milipay.common.error.BizException;
import com.pay.milipay.common.error.CommonErrorCode;
import com.pay.milipay.settle.entity.SettleOrderPO;
import com.pay.milipay.settle.mapper.SettleOrderMapper;
import java.time.LocalDateTime;
import java.util.UUID;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

/**
 * 结算单计算（P2-10）：应结 = 交易总额 − 手续费 − 退款 − 调账 − 争议冻结 − 欠款抵扣。
 * 六项不可漏；结果必须非负；同租户/账期/周期唯一。
 */
@Service
@ConditionalOnProperty(prefix = "pay.settle", name = "enabled", havingValue = "true")
public class SettleService {

    private final SettleOrderMapper settleMapper;

    public SettleService(SettleOrderMapper settleMapper) {
        this.settleMapper = settleMapper;
    }

    public record CalculateCommand(String tenantId, String period, String cycle, long gross,
                                   long fee, long refundAmt, long adjustAmt, long disputeFrozen,
                                   long arrearsDeduction) {
    }

    public SettleOrderPO calculate(CalculateCommand command) {
        if (command == null || command.tenantId() == null || command.period() == null
                || command.cycle() == null) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        long net = command.gross() - command.fee() - command.refundAmt() - command.adjustAmt()
                - command.disputeFrozen() - command.arrearsDeduction();
        if (command.gross() < 0 || command.fee() < 0 || command.refundAmt() < 0
                || command.disputeFrozen() < 0 || command.arrearsDeduction() < 0 || net < 0) {
            throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION, "结算金额非法或为负");
        }
        SettleOrderPO existing = settleMapper.selectOne(new QueryWrapper<SettleOrderPO>()
                .eq("tenant_id", command.tenantId()).eq("period", command.period())
                .eq("cycle", command.cycle()).last("LIMIT 1"));
        if (existing != null) {
            return existing;
        }
        SettleOrderPO po = new SettleOrderPO();
        po.settleNo = "SO" + System.currentTimeMillis() + UUID.randomUUID().toString().substring(0, 4);
        po.tenantId = command.tenantId();
        po.period = command.period();
        po.cycle = command.cycle();
        po.gross = command.gross();
        po.fee = command.fee();
        po.refundAmt = command.refundAmt();
        po.adjustAmt = command.adjustAmt();
        po.disputeFrozen = command.disputeFrozen();
        po.arrearsDeduction = command.arrearsDeduction();
        po.net = net;
        po.status = "CALCULATED";
        po.calcAt = LocalDateTime.now();
        settleMapper.insert(po);
        return po;
    }

    public SettleOrderPO confirm(String tenantId, String settleNo, String confirmedBy) {
        SettleOrderPO po = require(tenantId, settleNo);
        if (!"CALCULATED".equals(po.status)) {
            throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION);
        }
        po.status = "CONFIRMED";
        po.confirmedBy = confirmedBy;
        settleMapper.updateById(po);
        return po;
    }

    public SettleOrderPO require(String tenantId, String settleNo) {
        SettleOrderPO po = settleMapper.selectOne(new QueryWrapper<SettleOrderPO>()
                .eq("tenant_id", tenantId).eq("settle_no", settleNo).last("LIMIT 1"));
        if (po == null) {
            throw new BizException(CommonErrorCode.RESOURCE_NOT_FOUND);
        }
        return po;
    }
}
