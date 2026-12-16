package com.pay.milipay.settle.controller.dto;

import com.pay.milipay.isolation.security.SecurityContext;
import com.pay.milipay.isolation.security.TokenClaims;
import com.pay.milipay.common.api.Result;
import com.pay.milipay.common.error.BizException;
import com.pay.milipay.common.error.CommonErrorCode;
import com.pay.milipay.common.trace.TraceContext;
import com.pay.milipay.isolation.context.DataScope;
import com.pay.milipay.settle.repository.model.AccountBalancePO;
import com.pay.milipay.settle.repository.model.AccountFlowPO;
import com.pay.milipay.settle.repository.model.PayoutOrderPO;
import com.pay.milipay.settle.repository.model.SettleOrderPO;
import com.pay.milipay.settle.repository.model.VoucherPO;
import com.pay.milipay.settle.service.SettleQueryService;
import com.pay.milipay.settle.service.InvoiceService;
import com.pay.milipay.settle.service.ProfitService;
import com.pay.milipay.settle.service.SplitService;
import com.pay.milipay.settle.service.LedgerService;
import com.pay.milipay.settle.service.SettleService;
import com.pay.milipay.settle.service.PayoutService;
import com.pay.milipay.settle.repository.model.ProfitOrderPO;
import com.pay.milipay.settle.repository.model.ProfitBillPO;
import com.pay.milipay.settle.repository.model.SplitOrderPO;
import com.pay.milipay.settle.repository.model.InvoicePO;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import java.util.List;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;

/** §10.7：收款户名与账号同时登记，作为回单七要素比对基准。 */
public record PayoutCreateRequest(String tenantId, String settleNo, Long amount,
                                  String payeeAccountNo, String mchNo, String accountNo,
                                  String payeeName) {

    /** 兼容旧 6 参调用。 */
    public PayoutCreateRequest(String tenantId, String settleNo, Long amount,
                               String payeeAccountNo, String mchNo, String accountNo) {
        this(tenantId, settleNo, amount, payeeAccountNo, mchNo, accountNo, null);
    }
}
