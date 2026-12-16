package com.pay.milipay.trade.repository.model;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import java.time.LocalDateTime;

/** order_attribution_snapshot（26 T-40）：七项归属快照，结算按快照不按当前配置。 */
@TableName("order_attribution_snapshot")
public class OrderAttributionSnapshotPO {
    @TableId(value="id", type=IdType.AUTO)
    public Long id;
    public Integer version;
    public LocalDateTime createdAt;
    public LocalDateTime updatedAt;
    public String createdBy;
    public String updatedBy;
    public String traceId;
    public String payNo;
    public String tenantId;
    public String bizOwner;
    public String routeOwner;
    public String channelCode;
    public String sourceNo;
    public String appId;
    public String costVersion;
    public String rateVersion;
    public String snapshotHash;
    public LocalDateTime snapshotAt;
}
