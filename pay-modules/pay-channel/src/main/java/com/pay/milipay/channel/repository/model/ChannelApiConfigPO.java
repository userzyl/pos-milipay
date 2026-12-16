package com.pay.milipay.channel.repository.model;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

/** channel_api_config（TRD-08）：渠道场景接口地址配置，按 mode 区分直连与服务商模式。 */
@TableName("channel_api_config")
public class ChannelApiConfigPO {

    @TableId(value = "id", type = IdType.AUTO)
    public Long id;
    public Integer version;
    public java.time.LocalDateTime createdAt;
    public java.time.LocalDateTime updatedAt;
    public String createdBy;
    public String updatedBy;
    public String traceId;
    public String channelCode;
    public String sceneCode;

    /** DIRECT / PARTNER（V51）；空值由 DDL 默认 DIRECT 兜底。 */
    public String mode;

    public String apiPath;
    public String httpMethod;
    public String contentType;
    public String status;
    public String remark;
}
