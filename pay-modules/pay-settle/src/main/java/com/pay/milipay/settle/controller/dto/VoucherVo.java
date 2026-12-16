package com.pay.milipay.settle.controller.dto;
import java.math.*;
import java.time.*;

import com.pay.milipay.settle.repository.model.VoucherPO;

import com.pay.milipay.common.api.PageResult;
import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;
import java.time.LocalDateTime;

/** VoucherPO 的响应 VO；字段与 DO 一一对应，schema 名冻结为 VoucherPO。 */
@Schema(name = "VoucherPO")
public class VoucherVo {

    public Long id;
    public Integer version;
    public LocalDateTime createdAt;
    public LocalDateTime updatedAt;
    public String createdBy;
    public String updatedBy;
    public String traceId;
    public String voucherNo;
    public String tenantId;
    public String bizType;
    public String refNo;
    public Integer entryCnt;
    public Long debitTotal;
    public Long creditTotal;
    public Integer balanced;
    public String period;
    public LocalDateTime postedAt;

    public static VoucherVo of(VoucherPO src) {
        if (src == null) {
            return null;
        }
        VoucherVo v = new VoucherVo();
        v.id = src.id;
        v.version = src.version;
        v.createdAt = src.createdAt;
        v.updatedAt = src.updatedAt;
        v.createdBy = src.createdBy;
        v.updatedBy = src.updatedBy;
        v.traceId = src.traceId;
        v.voucherNo = src.voucherNo;
        v.tenantId = src.tenantId;
        v.bizType = src.bizType;
        v.refNo = src.refNo;
        v.entryCnt = src.entryCnt;
        v.debitTotal = src.debitTotal;
        v.creditTotal = src.creditTotal;
        v.balanced = src.balanced;
        v.period = src.period;
        v.postedAt = src.postedAt;
        return v;
    }

    public static List<VoucherVo> ofList(List<VoucherPO> src) {
        return src == null ? List.of() : src.stream().map(VoucherVo::of).toList();
    }

    public static PageResult<VoucherVo> ofPage(PageResult<VoucherPO> src) {
        return PageResult.of(ofList(src.list()), src.total(), src.hasMore());
    }
}
