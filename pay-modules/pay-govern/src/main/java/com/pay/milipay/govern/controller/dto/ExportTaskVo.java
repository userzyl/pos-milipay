package com.pay.milipay.govern.controller.dto;

import com.pay.milipay.govern.repository.model.ExportTaskPO;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.LocalDateTime;

/** ExportTaskPO 的响应 VO；schema 名冻结为 ExportTaskPO。 */
@Schema(name = "ExportTaskPO")
public class ExportTaskVo {

    public Long id;
    public Integer version;
    public LocalDateTime createdAt;
    public LocalDateTime updatedAt;
    public String updatedBy;
    public String traceId;
    public String exportNo;
    public String tenantId;
    public String exportType;
    public String filterJson;
    public Integer rowCnt;
    public String fileRef;
    public String status;
    public String createdBy;
    public LocalDateTime finishedAt;

    public static ExportTaskVo of(ExportTaskPO src) {
        if (src == null) {
            return null;
        }
        ExportTaskVo v = new ExportTaskVo();
        v.id = src.id;
        v.version = src.version;
        v.createdAt = src.createdAt;
        v.updatedAt = src.updatedAt;
        v.updatedBy = src.updatedBy;
        v.traceId = src.traceId;
        v.exportNo = src.exportNo;
        v.tenantId = src.tenantId;
        v.exportType = src.exportType;
        v.filterJson = src.filterJson;
        v.rowCnt = src.rowCnt;
        v.fileRef = src.fileRef;
        v.status = src.status;
        v.createdBy = src.createdBy;
        v.finishedAt = src.finishedAt;
        return v;
    }
}
