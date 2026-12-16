package com.pay.milipay.channel.controller.dto;
import java.math.*;
import java.time.*;

import com.pay.milipay.channel.repository.model.ChannelMaintainWindowPO;

import com.pay.milipay.common.api.PageResult;
import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;
import java.lang.Integer;
import java.time.LocalDateTime;

/** ChannelMaintainWindowPO 的响应 VO；字段与 DO 一一对应，schema 名冻结为 ChannelMaintainWindowPO。 */
@Schema(name = "ChannelMaintainWindowPO")
public class ChannelMaintainWindowVo {

    public Long id;
    public Integer version;
    public java.time.LocalDateTime createdAt;
    public java.time.LocalDateTime updatedAt;
    public String createdBy;
    public String updatedBy;
    public String traceId;
    public String channelCode;
    public java.time.LocalDateTime windowStart;
    public java.time.LocalDateTime windowEnd;
    public String scopeJson;
    public String reason;
    public String status;

    public static ChannelMaintainWindowVo of(ChannelMaintainWindowPO src) {
        if (src == null) {
            return null;
        }
        ChannelMaintainWindowVo v = new ChannelMaintainWindowVo();
        v.id = src.id;
        v.version = src.version;
        v.createdAt = src.createdAt;
        v.updatedAt = src.updatedAt;
        v.createdBy = src.createdBy;
        v.updatedBy = src.updatedBy;
        v.traceId = src.traceId;
        v.channelCode = src.channelCode;
        v.windowStart = src.windowStart;
        v.windowEnd = src.windowEnd;
        v.scopeJson = src.scopeJson;
        v.reason = src.reason;
        v.status = src.status;
        return v;
    }

    public static List<ChannelMaintainWindowVo> ofList(List<ChannelMaintainWindowPO> src) {
        return src == null ? List.of() : src.stream().map(ChannelMaintainWindowVo::of).toList();
    }

    public static PageResult<ChannelMaintainWindowVo> ofPage(PageResult<ChannelMaintainWindowPO> src) {
        return PageResult.of(ofList(src.list()), src.total(), src.hasMore());
    }
}
