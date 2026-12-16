package com.pay.milipay.recon.controller.dto;
import java.math.*;
import java.time.*;

import com.pay.milipay.recon.repository.model.ReconDiffPO;

import com.pay.milipay.common.api.PageResult;
import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;


/** ReconDiffPO 的响应 VO；字段与 DO 一一对应，schema 名冻结为 ReconDiffPO。 */
@Schema(name = "ReconDiffPO")
public class ReconDiffVo {

    public Long id;
    public Integer version;
    public LocalDateTime createdAt;
    public LocalDateTime updatedAt;
    public String createdBy;
    public String updatedBy;
    public String traceId;
    public String diffNo;
    public String tenantId;
    public String batchNo;
    public Integer roundNo;
    public String diffType;
    public String payNo;
    public String channelTradeNo;
    public Long platformAmount;
    public Long channelAmount;
    public Long delta;
    public String owner;
    public LocalDateTime deadlineAt;
    public String action;
    public String reasonCode;
    public String poolType;
    public String status;
    public String resolution;
    public String evidenceRef;
    public String handler;
    public LocalDateTime closedAt;
    public Integer autoIgnored;
    public String ignoreReasonCode;
    public LocalDateTime handledAt;

    public static ReconDiffVo of(ReconDiffPO src) {
        if (src == null) {
            return null;
        }
        ReconDiffVo v = new ReconDiffVo();
        v.id = src.id;
        v.version = src.version;
        v.createdAt = src.createdAt;
        v.updatedAt = src.updatedAt;
        v.createdBy = src.createdBy;
        v.updatedBy = src.updatedBy;
        v.traceId = src.traceId;
        v.diffNo = src.diffNo;
        v.tenantId = src.tenantId;
        v.batchNo = src.batchNo;
        v.roundNo = src.roundNo;
        v.diffType = src.diffType;
        v.payNo = src.payNo;
        v.channelTradeNo = src.channelTradeNo;
        v.platformAmount = src.platformAmount;
        v.channelAmount = src.channelAmount;
        v.delta = src.delta;
        v.owner = src.owner;
        v.deadlineAt = src.deadlineAt;
        v.action = src.action;
        v.reasonCode = src.reasonCode;
        v.poolType = src.poolType;
        v.status = src.status;
        v.resolution = src.resolution;
        v.evidenceRef = src.evidenceRef;
        v.handler = src.handler;
        v.closedAt = src.closedAt;
        v.autoIgnored = src.autoIgnored;
        v.ignoreReasonCode = src.ignoreReasonCode;
        v.handledAt = src.handledAt;
        return v;
    }

    public static List<ReconDiffVo> ofList(List<ReconDiffPO> src) {
        return src == null ? List.of() : src.stream().map(ReconDiffVo::of).toList();
    }

    public static PageResult<ReconDiffVo> ofPage(PageResult<ReconDiffPO> src) {
        return PageResult.of(ofList(src.list()), src.total(), src.hasMore());
    }
}
