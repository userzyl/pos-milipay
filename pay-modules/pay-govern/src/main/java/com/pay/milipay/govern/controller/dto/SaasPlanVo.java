package com.pay.milipay.govern.controller.dto;
import java.math.*;
import java.time.*;

import com.pay.milipay.govern.repository.model.SaasPlanPO;

import com.pay.milipay.common.api.PageResult;
import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;


/** SaasPlanPO 的响应 VO；字段与 DO 一一对应，schema 名冻结为 SaasPlanPO。 */
@Schema(name = "SaasPlanPO")
public class SaasPlanVo {

    public Long id;
    public Integer version;
    public LocalDateTime createdAt;
    public LocalDateTime updatedAt;
    public String createdBy;
    public String updatedBy;
    public String traceId;
    public String planNo;
    public String planName;
    public String tier;
    public Integer quotaTxn;
    public Integer quotaMch;
    public Integer quotaSource;
    public String featureJson;
    public String menuCodes;
    public String slaLevel;
    public String supportLevel;
    public Long price;
    public String status;

    public static SaasPlanVo of(SaasPlanPO src) {
        if (src == null) {
            return null;
        }
        SaasPlanVo v = new SaasPlanVo();
        v.id = src.id;
        v.version = src.version;
        v.createdAt = src.createdAt;
        v.updatedAt = src.updatedAt;
        v.createdBy = src.createdBy;
        v.updatedBy = src.updatedBy;
        v.traceId = src.traceId;
        v.planNo = src.planNo;
        v.planName = src.planName;
        v.tier = src.tier;
        v.quotaTxn = src.quotaTxn;
        v.quotaMch = src.quotaMch;
        v.quotaSource = src.quotaSource;
        v.featureJson = src.featureJson;
        v.menuCodes = src.menuCodes;
        v.slaLevel = src.slaLevel;
        v.supportLevel = src.supportLevel;
        v.price = src.price;
        v.status = src.status;
        return v;
    }

    public static List<SaasPlanVo> ofList(List<SaasPlanPO> src) {
        return src == null ? List.of() : src.stream().map(SaasPlanVo::of).toList();
    }

    public static PageResult<SaasPlanVo> ofPage(PageResult<SaasPlanPO> src) {
        return PageResult.of(ofList(src.list()), src.total(), src.hasMore());
    }
}
