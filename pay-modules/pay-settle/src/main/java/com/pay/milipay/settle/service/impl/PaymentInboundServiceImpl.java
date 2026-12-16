package com.pay.milipay.settle.service.impl;

import com.pay.milipay.common.error.BizException;
import com.pay.milipay.common.error.CommonErrorCode;
import com.pay.milipay.settle.domain.enums.AccountCode;
import com.pay.milipay.settle.service.LedgerService;
import com.pay.milipay.settle.service.LedgerService.Direction;
import com.pay.milipay.settle.service.LedgerService.Leg;
import com.pay.milipay.settle.service.LedgerService.PostCommand;
import com.pay.milipay.settle.service.MerchantAccountService;
import com.pay.milipay.settle.service.PaymentInboundService;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

/**
 * 支付成功入账实现：先确保商户账户存在，再走记账引擎（余额+流水+凭证+分录同一事务）。
 */
@Service
@ConditionalOnProperty(prefix = "pay.settle", name = "enabled", havingValue = "true")
public class PaymentInboundServiceImpl implements PaymentInboundService,
        com.pay.milipay.contracts.settle.PaymentInboundApi {

    private final LedgerService ledgerService;
    private final MerchantAccountService merchantAccountService;

    public PaymentInboundServiceImpl(LedgerService ledgerService,
                                     MerchantAccountService merchantAccountService) {
        this.ledgerService = ledgerService;
        this.merchantAccountService = merchantAccountService;
    }

    @Override
    public boolean postPayIn(String tenantId, String mchNo, String payNo, long paidFen, long feeFen) {
        return post(tenantId, mchNo, payNo, payNo, paidFen, feeFen, null);
    }

    /** F04：失败×成功补记渠道入账；只写 PAY_IN，不改订单状态。 */
    @Override
    public boolean postChannelInboundForAbnormal(String tenantId, String mchNo, String payNo,
                                                 long amountFen) {
        // 独立幂等键，避免与正常支付入账共用 ref_no 而互相吞掉
        return post(tenantId, mchNo, payNo, "ABN-IN:" + payNo, amountFen, 0,
                "ABNORMAL_INBOUND");
    }

    private boolean post(String tenantId, String mchNo, String payNo, String refNo, long paidFen,
                         long feeFen, String reasonCode) {
        if (isBlank(tenantId) || isBlank(mchNo) || isBlank(payNo)) {
            throw new BizException(CommonErrorCode.PARAM_MISSING, "入账缺少租户/商户/支付单号");
        }
        if (paidFen <= 0) {
            throw new BizException(CommonErrorCode.AMOUNT_INVALID, "实付金额必须大于 0");
        }
        if (feeFen < 0 || feeFen > paidFen) {
            throw new BizException(CommonErrorCode.AMOUNT_INVALID, "手续费越界: fee=" + feeFen + " paid=" + paidFen);
        }
        long netFen = paidFen - feeFen;
        String accountNo = merchantAccountService.ensureOpen(tenantId, mchNo);

        List<Leg> legs = new ArrayList<>();
        // 商户子账余额增加（IN），但会计分录为贷方（应付商户结算款增加）。
        legs.add(new Leg(accountNo, AccountCode.PAYABLE_MERCHANT_SETTLE.code(),
                Direction.IN, netFen, false, LedgerService.EntrySide.CREDIT));
        // 平台应收渠道款增加：借方。
        legs.add(Leg.gl(AccountCode.RECEIVABLE_CHANNEL.code(), Direction.IN, paidFen,
                LedgerService.EntrySide.DEBIT));
        if (feeFen > 0) {
            // 手续费收入：贷方。
            legs.add(Leg.gl(AccountCode.FEE_INCOME.code(), Direction.OUT, feeFen,
                    LedgerService.EntrySide.CREDIT));
        }
        PostCommand command = new PostCommand(tenantId, BIZ_TYPE, refNo, "SYSTEM",
                LocalDateTime.now(), legs, reasonCode, null, mchNo);
        // 幂等命中时记账引擎直接返回既有凭证，同样视为已入账。
        return ledgerService.post(command).voucherNo() != null;
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }
}