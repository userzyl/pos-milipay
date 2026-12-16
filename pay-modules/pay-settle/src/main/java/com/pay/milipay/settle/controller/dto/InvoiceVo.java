package com.pay.milipay.settle.controller.dto;
import java.math.*;
import java.time.*;

import com.pay.milipay.settle.repository.model.InvoicePO;

import com.pay.milipay.common.api.PageResult;
import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;


/** InvoicePO 的响应 VO；字段与 DO 一一对应，schema 名冻结为 InvoicePO。 */
@Schema(name = "InvoicePO")
public class InvoiceVo {

    public Long id;
    public Integer version;
    public LocalDateTime createdAt;
    public LocalDateTime updatedAt;
    public String createdBy;
    public String updatedBy;
    public String traceId;
    public String invoiceNo;
    public String tenantId;
    public String invoiceType;
    public String originInvoiceNo;
    public String scope;
    public String period;
    public String requestNo;
    public Long amount;
    public Integer taxRateBp;
    public Long taxAmount;
    public String buyerName;
    public String status;
    public LocalDateTime requestedAt;
    public LocalDateTime issuedAt;
    public LocalDateTime deliveredAt;
    public String fileRef;

    public static InvoiceVo of(InvoicePO src) {
        if (src == null) {
            return null;
        }
        InvoiceVo v = new InvoiceVo();
        v.id = src.id;
        v.version = src.version;
        v.createdAt = src.createdAt;
        v.updatedAt = src.updatedAt;
        v.createdBy = src.createdBy;
        v.updatedBy = src.updatedBy;
        v.traceId = src.traceId;
        v.invoiceNo = src.invoiceNo;
        v.tenantId = src.tenantId;
        v.invoiceType = src.invoiceType;
        v.originInvoiceNo = src.originInvoiceNo;
        v.scope = src.scope;
        v.period = src.period;
        v.requestNo = src.requestNo;
        v.amount = src.amount;
        v.taxRateBp = src.taxRateBp;
        v.taxAmount = src.taxAmount;
        v.buyerName = src.buyerName;
        v.status = src.status;
        v.requestedAt = src.requestedAt;
        v.issuedAt = src.issuedAt;
        v.deliveredAt = src.deliveredAt;
        v.fileRef = src.fileRef;
        return v;
    }

    public static List<InvoiceVo> ofList(List<InvoicePO> src) {
        return src == null ? List.of() : src.stream().map(InvoiceVo::of).toList();
    }

    public static PageResult<InvoiceVo> ofPage(PageResult<InvoicePO> src) {
        return PageResult.of(ofList(src.list()), src.total(), src.hasMore());
    }
}
