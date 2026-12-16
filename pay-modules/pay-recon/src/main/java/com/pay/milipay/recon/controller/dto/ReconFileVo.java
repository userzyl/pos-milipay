package com.pay.milipay.recon.controller.dto;
import java.math.*;
import java.time.*;

import com.pay.milipay.recon.repository.model.ReconFilePO;

import com.pay.milipay.common.api.PageResult;
import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;


/** ReconFilePO 的响应 VO；字段与 DO 一一对应，schema 名冻结为 ReconFilePO。 */
@Schema(name = "ReconFilePO")
public class ReconFileVo {

    public Long id;
    public Integer version;
    public LocalDateTime createdAt;
    public LocalDateTime updatedAt;
    public String createdBy;
    public String updatedBy;
    public String traceId;
    public String fileNo;
    public String channelCode;
    public LocalDate settleDate;
    public String fileName;
    public String fileHash;
    public Integer fileRows;
    public Long fileAmount;
    public String sourceUrl;
    public LocalDateTime fetchAt;
    public String status;
    public String errorMsg;

    public static ReconFileVo of(ReconFilePO src) {
        if (src == null) {
            return null;
        }
        ReconFileVo v = new ReconFileVo();
        v.id = src.id;
        v.version = src.version;
        v.createdAt = src.createdAt;
        v.updatedAt = src.updatedAt;
        v.createdBy = src.createdBy;
        v.updatedBy = src.updatedBy;
        v.traceId = src.traceId;
        v.fileNo = src.fileNo;
        v.channelCode = src.channelCode;
        v.settleDate = src.settleDate;
        v.fileName = src.fileName;
        v.fileHash = src.fileHash;
        v.fileRows = src.fileRows;
        v.fileAmount = src.fileAmount;
        v.sourceUrl = src.sourceUrl;
        v.fetchAt = src.fetchAt;
        v.status = src.status;
        v.errorMsg = src.errorMsg;
        return v;
    }

    public static List<ReconFileVo> ofList(List<ReconFilePO> src) {
        return src == null ? List.of() : src.stream().map(ReconFileVo::of).toList();
    }

    public static PageResult<ReconFileVo> ofPage(PageResult<ReconFilePO> src) {
        return PageResult.of(ofList(src.list()), src.total(), src.hasMore());
    }
}
