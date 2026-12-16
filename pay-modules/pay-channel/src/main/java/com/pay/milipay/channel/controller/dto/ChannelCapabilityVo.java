package com.pay.milipay.channel.controller.dto;
import java.math.*;
import java.time.*;

import com.pay.milipay.channel.repository.model.ChannelCapabilityPO;

import com.pay.milipay.common.api.PageResult;
import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;
import java.lang.Integer;
import java.time.LocalDateTime;

/** ChannelCapabilityPO 的响应 VO；字段与 DO 一一对应，schema 名冻结为 ChannelCapabilityPO。 */
@Schema(name = "ChannelCapabilityPO")
public class ChannelCapabilityVo {

    public Long id;
    public java.time.LocalDateTime createdAt;
    public java.time.LocalDateTime updatedAt;
    public String createdBy;
    public String updatedBy;
    public String traceId;
    public String channelCode;
    public String sceneCode;
    public Integer supported;
    public String limitTier;
    public String settleMode;
    public String version;
    public java.time.LocalDateTime effectiveFrom;

    public static ChannelCapabilityVo of(ChannelCapabilityPO src) {
        if (src == null) {
            return null;
        }
        ChannelCapabilityVo v = new ChannelCapabilityVo();
        v.id = src.id;
        v.createdAt = src.createdAt;
        v.updatedAt = src.updatedAt;
        v.createdBy = src.createdBy;
        v.updatedBy = src.updatedBy;
        v.traceId = src.traceId;
        v.channelCode = src.channelCode;
        v.sceneCode = src.sceneCode;
        v.supported = src.supported;
        v.limitTier = src.limitTier;
        v.settleMode = src.settleMode;
        v.version = src.version;
        v.effectiveFrom = src.effectiveFrom;
        return v;
    }

    public static List<ChannelCapabilityVo> ofList(List<ChannelCapabilityPO> src) {
        return src == null ? List.of() : src.stream().map(ChannelCapabilityVo::of).toList();
    }

    public static PageResult<ChannelCapabilityVo> ofPage(PageResult<ChannelCapabilityPO> src) {
        return PageResult.of(ofList(src.list()), src.total(), src.hasMore());
    }
}
