package com.pay.milipay.channel.controller.dto;
import java.math.*;
import java.time.*;

import com.pay.milipay.channel.repository.model.CategoryPO;

import com.pay.milipay.common.api.PageResult;
import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;
import java.lang.Long;
import java.lang.Integer;
import java.time.LocalDateTime;

/** CategoryPO 的响应 VO；字段与 DO 一一对应，schema 名冻结为 CategoryPO。 */
@Schema(name = "CategoryPO")
public class CategoryVo {

    public Long id;
    public Integer version;
    public java.time.LocalDateTime createdAt;
    public java.time.LocalDateTime updatedAt;
    public String createdBy;
    public String updatedBy;
    public String traceId;
    public String categoryCode;
    public String categoryName;
    public String mcc;
    public String parentCode;
    public Integer rateFloor;
    public Integer rateCap;
    public Long limitDaily;
    public Integer forbidden;
    public String status;

    public static CategoryVo of(CategoryPO src) {
        if (src == null) {
            return null;
        }
        CategoryVo v = new CategoryVo();
        v.id = src.id;
        v.version = src.version;
        v.createdAt = src.createdAt;
        v.updatedAt = src.updatedAt;
        v.createdBy = src.createdBy;
        v.updatedBy = src.updatedBy;
        v.traceId = src.traceId;
        v.categoryCode = src.categoryCode;
        v.categoryName = src.categoryName;
        v.mcc = src.mcc;
        v.parentCode = src.parentCode;
        v.rateFloor = src.rateFloor;
        v.rateCap = src.rateCap;
        v.limitDaily = src.limitDaily;
        v.forbidden = src.forbidden;
        v.status = src.status;
        return v;
    }

    public static List<CategoryVo> ofList(List<CategoryPO> src) {
        return src == null ? List.of() : src.stream().map(CategoryVo::of).toList();
    }

    public static PageResult<CategoryVo> ofPage(PageResult<CategoryPO> src) {
        return PageResult.of(ofList(src.list()), src.total(), src.hasMore());
    }
}
