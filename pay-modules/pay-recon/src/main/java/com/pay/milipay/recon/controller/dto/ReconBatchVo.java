package com.pay.milipay.recon.controller.dto;
import java.math.*;
import java.time.*;

import com.pay.milipay.recon.repository.model.ReconBatchPO;

import com.pay.milipay.common.api.PageResult;
import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;


/** ReconBatchPO 的响应 VO；字段与 DO 一一对应，schema 名冻结为 ReconBatchPO。 */
@Schema(name = "ReconBatchPO")
public class ReconBatchVo {

    public Long id;
    public Integer version;
    public LocalDateTime createdAt;
    public LocalDateTime updatedAt;
    public String createdBy;
    public String updatedBy;
    public String traceId;
    public String batchNo;
    public String channelCode;
    public LocalDate settleDate;
    public Integer roundNo;
    public String fileRef;
    public Integer fileRows;
    public Long fileAmount;
    public Integer platformCnt;
    public Long platformAmount;
    public Integer matchedCnt;
    public Integer diffCnt;
    public Integer platformOnlyCnt;
    public Integer channelOnlyCnt;
    public String status;
    public LocalDateTime startedAt;
    public LocalDateTime finishedAt;
    public String operator;

    public static ReconBatchVo of(ReconBatchPO src) {
        if (src == null) {
            return null;
        }
        ReconBatchVo v = new ReconBatchVo();
        v.id = src.id;
        v.version = src.version;
        v.createdAt = src.createdAt;
        v.updatedAt = src.updatedAt;
        v.createdBy = src.createdBy;
        v.updatedBy = src.updatedBy;
        v.traceId = src.traceId;
        v.batchNo = src.batchNo;
        v.channelCode = src.channelCode;
        v.settleDate = src.settleDate;
        v.roundNo = src.roundNo;
        v.fileRef = src.fileRef;
        v.fileRows = src.fileRows;
        v.fileAmount = src.fileAmount;
        v.platformCnt = src.platformCnt;
        v.platformAmount = src.platformAmount;
        v.matchedCnt = src.matchedCnt;
        v.diffCnt = src.diffCnt;
        v.platformOnlyCnt = src.platformOnlyCnt;
        v.channelOnlyCnt = src.channelOnlyCnt;
        v.status = src.status;
        v.startedAt = src.startedAt;
        v.finishedAt = src.finishedAt;
        v.operator = src.operator;
        return v;
    }

    public static List<ReconBatchVo> ofList(List<ReconBatchPO> src) {
        return src == null ? List.of() : src.stream().map(ReconBatchVo::of).toList();
    }

    public static PageResult<ReconBatchVo> ofPage(PageResult<ReconBatchPO> src) {
        return PageResult.of(ofList(src.list()), src.total(), src.hasMore());
    }
}
