package com.pay.milipay.risk.controller.dto;
import java.math.*;
import java.time.*;

import com.pay.milipay.risk.repository.model.EvidencePackagePO;

import com.pay.milipay.common.api.PageResult;
import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;


/** EvidencePackagePO 的响应 VO；字段与 DO 一一对应，schema 名冻结为 EvidencePackagePO。 */
@Schema(name = "EvidencePackagePO")
public class EvidencePackageVo {

    public Long id;
    public Integer version;
    public java.time.LocalDateTime createdAt;
    public java.time.LocalDateTime updatedAt;
    public String createdBy;
    public String updatedBy;
    public String traceId;
    public String packageNo;
    public String holdNo;
    public String tenantId;
    public String scope;
    public Integer rowCnt;
    public String fileRef;
    public String fileHash;
    public String generatedBy;
    public String approvedBy;
    public String purpose;
    public java.time.LocalDateTime generatedAt;

    public static EvidencePackageVo of(EvidencePackagePO src) {
        if (src == null) {
            return null;
        }
        EvidencePackageVo v = new EvidencePackageVo();
        v.id = src.id;
        v.version = src.version;
        v.createdAt = src.createdAt;
        v.updatedAt = src.updatedAt;
        v.createdBy = src.createdBy;
        v.updatedBy = src.updatedBy;
        v.traceId = src.traceId;
        v.packageNo = src.packageNo;
        v.holdNo = src.holdNo;
        v.tenantId = src.tenantId;
        v.scope = src.scope;
        v.rowCnt = src.rowCnt;
        v.fileRef = src.fileRef;
        v.fileHash = src.fileHash;
        v.generatedBy = src.generatedBy;
        v.approvedBy = src.approvedBy;
        v.purpose = src.purpose;
        v.generatedAt = src.generatedAt;
        return v;
    }

    public static List<EvidencePackageVo> ofList(List<EvidencePackagePO> src) {
        return src == null ? List.of() : src.stream().map(EvidencePackageVo::of).toList();
    }

    public static PageResult<EvidencePackageVo> ofPage(PageResult<EvidencePackagePO> src) {
        return PageResult.of(ofList(src.list()), src.total(), src.hasMore());
    }
}
