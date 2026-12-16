package com.pay.milipay.govern.controller.dto;
import java.math.*;
import java.time.*;

import com.pay.milipay.govern.repository.model.SaasUsagePO;

import com.pay.milipay.common.api.PageResult;
import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;


/** SaasUsagePO 的响应 VO；字段与 DO 一一对应，schema 名冻结为 SaasUsagePO。 */
@Schema(name = "SaasUsagePO")
public class SaasUsageVo {

    public Long id;
    public Integer version;
    public LocalDateTime createdAt;
    public LocalDateTime updatedAt;
    public String createdBy;
    public String updatedBy;
    public String traceId;
    public String usageNo;
    public String tenantId;
    public String period;
    public String metric;
    public Long qty;
    public Long billableQty;
    public String ruleVersion;
    public String traceRef;

    public static SaasUsageVo of(SaasUsagePO src) {
        if (src == null) {
            return null;
        }
        SaasUsageVo v = new SaasUsageVo();
        v.id = src.id;
        v.version = src.version;
        v.createdAt = src.createdAt;
        v.updatedAt = src.updatedAt;
        v.createdBy = src.createdBy;
        v.updatedBy = src.updatedBy;
        v.traceId = src.traceId;
        v.usageNo = src.usageNo;
        v.tenantId = src.tenantId;
        v.period = src.period;
        v.metric = src.metric;
        v.qty = src.qty;
        v.billableQty = src.billableQty;
        v.ruleVersion = src.ruleVersion;
        v.traceRef = src.traceRef;
        return v;
    }

    public static List<SaasUsageVo> ofList(List<SaasUsagePO> src) {
        return src == null ? List.of() : src.stream().map(SaasUsageVo::of).toList();
    }

    public static PageResult<SaasUsageVo> ofPage(PageResult<SaasUsagePO> src) {
        return PageResult.of(ofList(src.list()), src.total(), src.hasMore());
    }
}
