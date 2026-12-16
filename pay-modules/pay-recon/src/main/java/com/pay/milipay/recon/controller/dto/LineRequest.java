package com.pay.milipay.recon.controller.dto;

import com.pay.milipay.isolation.security.SecurityContext;
import com.pay.milipay.isolation.security.TokenClaims;
import com.pay.milipay.common.api.Result;
import com.pay.milipay.common.error.BizException;
import com.pay.milipay.common.error.CommonErrorCode;
import com.pay.milipay.common.trace.TraceContext;
import com.pay.milipay.isolation.context.DataScope;
import com.pay.milipay.recon.repository.model.ReconBatchPO;
import com.pay.milipay.recon.repository.model.ReconDiffPO;
import com.pay.milipay.recon.repository.model.ReconFilePO;
import com.pay.milipay.recon.service.ReconFileService;
import com.pay.milipay.recon.service.ReconQueryService;
import com.pay.milipay.recon.service.ReconService;
import java.time.LocalDate;
import java.util.List;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;

public record LineRequest(String tenantId, String mchNo, String payNo, String channelTradeNo,
                          Long amount, Long fee, String status, String outTradeNo) {
    /** 兼容旧请求体：out_trade_no 可选（S08 归并加固）。 */
    public LineRequest(String tenantId, String mchNo, String payNo, String channelTradeNo,
                       Long amount, Long fee, String status) {
        this(tenantId, mchNo, payNo, channelTradeNo, amount, fee, status, null);
    }
}
