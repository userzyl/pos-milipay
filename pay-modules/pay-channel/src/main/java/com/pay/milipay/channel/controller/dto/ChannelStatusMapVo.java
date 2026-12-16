package com.pay.milipay.channel.controller.dto;
import java.math.*;
import java.time.*;

import com.pay.milipay.channel.repository.model.ChannelStatusMapPO;

import com.pay.milipay.common.api.PageResult;
import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;
import java.lang.Integer;
import java.time.LocalDateTime;

/** ChannelStatusMapPO 的响应 VO；字段与 DO 一一对应，schema 名冻结为 ChannelStatusMapPO。 */
@Schema(name = "ChannelStatusMapPO")
public class ChannelStatusMapVo {

    public Long id;
    public Integer version;
    public java.time.LocalDateTime createdAt;
    public java.time.LocalDateTime updatedAt;
    public String createdBy;
    public String updatedBy;
    public String traceId;
    public String channelCode;
    public String rawCode;
    public String platformStatus;
    public Integer retryable;
    public String mappedVersion;
    public String reason;
    public java.time.LocalDateTime effectiveFrom;

    public static ChannelStatusMapVo of(ChannelStatusMapPO src) {
        if (src == null) {
            return null;
        }
        ChannelStatusMapVo v = new ChannelStatusMapVo();
        v.id = src.id;
        v.version = src.version;
        v.createdAt = src.createdAt;
        v.updatedAt = src.updatedAt;
        v.createdBy = src.createdBy;
        v.updatedBy = src.updatedBy;
        v.traceId = src.traceId;
        v.channelCode = src.channelCode;
        v.rawCode = src.rawCode;
        v.platformStatus = src.platformStatus;
        v.retryable = src.retryable;
        v.mappedVersion = src.mappedVersion;
        v.reason = src.reason;
        v.effectiveFrom = src.effectiveFrom;
        return v;
    }

    public static List<ChannelStatusMapVo> ofList(List<ChannelStatusMapPO> src) {
        return src == null ? List.of() : src.stream().map(ChannelStatusMapVo::of).toList();
    }

    public static PageResult<ChannelStatusMapVo> ofPage(PageResult<ChannelStatusMapPO> src) {
        return PageResult.of(ofList(src.list()), src.total(), src.hasMore());
    }
}
