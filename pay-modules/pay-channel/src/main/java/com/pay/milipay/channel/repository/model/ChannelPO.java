package com.pay.milipay.channel.repository.model;

import java.lang.Integer;
import java.time.LocalDateTime;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

/**
 * channel 持久化对象（由已评审 DDL 生成）。
 * 字段与表列一一对应；金额为 long 分、费率为 int bp，禁止 double/BigDecimal 存金额。
 */
@TableName("channel")
public class ChannelPO {

    @TableId(value = "id", type = IdType.AUTO)
    public Long id;

    /** version */
    public Integer version;

    /** created_at */
    public java.time.LocalDateTime createdAt;

    /** updated_at */
    public java.time.LocalDateTime updatedAt;

    /** created_by */
    public String createdBy;

    /** updated_by */
    public String updatedBy;

    /** trace_id */
    public String traceId;

    /** channel_code */
    public String channelCode;

    /** channel_name */
    public String channelName;

    /** channel_type */
    public String channelType;

    /** coop_level */
    public String coopLevel;

    /** access_mode：DIRECT 直签 / TRANSIT 上游转接（§4.10.1） */
    public String accessMode;

    /** merchant_no：归属通道商（签约主体，§4.1） */
    public String merchantNo;

    /** adapter_impl：SPI 适配器实现标识；空 = 未实现 */
    public String adapterImpl;

    /** adapter_ready：适配器是否已实现；false 时禁止新建号源 */
    public Boolean adapterReady;

    /** default_cost_version：默认成本版本 */
    public String defaultCostVersion;

    /** maintain_window：默认维护窗口 */
    public String maintainWindow;

    /** settle_mode：结算方式 T1 / D1 / D0 / T+N */
    public String settleMode;

    /** api_version：接口配置版本（展示用） */
    public String apiVersion;

    /** upstream_code */
    public String upstreamCode;

    /** status */
    public String status;

    /** sort_no */
    public Integer sortNo;

    /** remark */
    public String remark;
}
