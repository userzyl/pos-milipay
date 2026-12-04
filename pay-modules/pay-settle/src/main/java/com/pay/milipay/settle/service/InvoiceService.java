package com.pay.milipay.settle.service;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.pay.milipay.common.error.BizException;
import com.pay.milipay.common.error.CommonErrorCode;
import com.pay.milipay.settle.entity.InvoicePO;
import com.pay.milipay.settle.mapper.InvoiceMapper;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

/**
 * 发票与红冲（P2-10）：只追加；红票必须引用原蓝票且金额一致，红冲后原票不可再交付。
 */
@Service
@ConditionalOnProperty(prefix = "pay.settle", name = "enabled", havingValue = "true")
public class InvoiceService {

    private final InvoiceMapper mapper;

    public InvoiceService(InvoiceMapper mapper) {
        this.mapper = mapper;
    }

    public InvoicePO issue(String tenantId, String type, String originNo, String scope, long amount,
                           int taxRateBp, String buyerName) {
        if (amount <= 0 || taxRateBp < 0 || taxRateBp > 10000 || buyerName == null) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        String status = "ISSUED";
        if ("RED".equals(type)) {
            if (originNo == null) {
                throw new BizException(CommonErrorCode.PARAM_MISSING, "红票必须引用原票");
            }
            InvoicePO origin = mapper.selectOne(new QueryWrapper<InvoicePO>()
                    .eq("tenant_id", tenantId).eq("invoice_no", originNo).last("LIMIT 1"));
            if (origin == null || !("ISSUED".equals(origin.status) || "DELIVERED".equals(origin.status))) {
                throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION, "原票不可红冲");
            }
            if (origin.amount != amount) {
                throw new BizException(CommonErrorCode.AMOUNT_INVALID, "红票金额必须等于原票");
            }
            origin.status = "RED_FLUSHED";
            mapper.updateById(origin);
            status = "ISSUED";
        }
        InvoicePO po = new InvoicePO();
        po.invoiceNo = "IV" + System.currentTimeMillis() + UUID.randomUUID().toString().substring(0, 4);
        po.tenantId = tenantId;
        po.invoiceType = type;
        po.originInvoiceNo = originNo;
        po.scope = scope;
        po.amount = amount;
        po.taxRateBp = taxRateBp;
        po.taxAmount = tax(amount, taxRateBp);
        po.buyerName = buyerName;
        po.status = status;
        po.requestedAt = LocalDateTime.now();
        po.issuedAt = LocalDateTime.now();
        mapper.insert(po);
        return po;
    }

    public InvoicePO deliver(String tenantId, String invoiceNo) {
        InvoicePO po = require(tenantId, invoiceNo);
        if (!"ISSUED".equals(po.status)) {
            throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION, "发票不可交付");
        }
        po.status = "DELIVERED";
        po.deliveredAt = LocalDateTime.now();
        mapper.updateById(po);
        return po;
    }

    public List<InvoicePO> list(String tenantId) {
        QueryWrapper<InvoicePO> q = new QueryWrapper<InvoicePO>().orderByDesc("id");
        if (tenantId != null && !tenantId.isBlank()) q.eq("tenant_id", tenantId);
        return mapper.selectList(q);
    }

    private InvoicePO require(String tenantId, String no) {
        InvoicePO po = mapper.selectOne(new QueryWrapper<InvoicePO>()
                .eq("tenant_id", tenantId).eq("invoice_no", no).last("LIMIT 1"));
        if (po == null) throw new BizException(CommonErrorCode.RESOURCE_NOT_FOUND);
        return po;
    }

    /** 价税合计口径：税额 = 价税合计 × 税率 /(10000+税率)，四舍五入。 */
    static long tax(long amountInclTax, int rateBp) {
        long denominator = 10000L + rateBp;
        long numerator = Math.multiplyExact(amountInclTax, (long) rateBp);
        return (numerator + denominator / 2) / denominator;
    }
}
