package com.pay.milipay.govern.controller.dto;
import java.math.*;
import java.time.*;

import com.pay.milipay.govern.repository.model.ConfigItemPO;

import com.pay.milipay.common.api.PageResult;
import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;


/** ConfigItemPO 的响应 VO；字段与 DO 一一对应，schema 名冻结为 ConfigItemPO。 */
@Schema(name = "ConfigItemPO")
public class ConfigItemVo {

    public Long id;
    public LocalDateTime createdAt;
    public LocalDateTime updatedAt;
    public String createdBy;
    public String updatedBy;
    public String traceId;
    public String configNo;
    public String scopeType;
    public String scopeRef;
    public String configKey;
    public String configValue;
    public Integer hotReload;
    public Integer version;
    public String status;

    public static ConfigItemVo of(ConfigItemPO src) {
        if (src == null) {
            return null;
        }
        ConfigItemVo v = new ConfigItemVo();
        v.id = src.id;
        v.createdAt = src.createdAt;
        v.updatedAt = src.updatedAt;
        v.createdBy = src.createdBy;
        v.updatedBy = src.updatedBy;
        v.traceId = src.traceId;
        v.configNo = src.configNo;
        v.scopeType = src.scopeType;
        v.scopeRef = src.scopeRef;
        v.configKey = src.configKey;
        v.configValue = src.configValue;
        v.hotReload = src.hotReload;
        v.version = src.version;
        v.status = src.status;
        return v;
    }

    public static List<ConfigItemVo> ofList(List<ConfigItemPO> src) {
        return src == null ? List.of() : src.stream().map(ConfigItemVo::of).toList();
    }

    public static PageResult<ConfigItemVo> ofPage(PageResult<ConfigItemPO> src) {
        return PageResult.of(ofList(src.list()), src.total(), src.hasMore());
    }
}
