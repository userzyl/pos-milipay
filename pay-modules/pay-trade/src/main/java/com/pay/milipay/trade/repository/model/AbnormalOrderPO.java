package com.pay.milipay.trade.repository.model;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import java.time.LocalDateTime;

/** abnormal_order（26 T-44）：三池异常单，24 小时处置截止。 */
@TableName("abnormal_order")
public class AbnormalOrderPO {
    @TableId(value="id", type=IdType.AUTO)
    public Long id;
    /** §9.9.1：异常池记录主键 abnormal_no（对客/检索稳定编号）。 */
    public String abnormalNo;
    public Integer version;
    public LocalDateTime createdAt;
    public LocalDateTime updatedAt;
    public String createdBy;
    public String updatedBy;
    public String traceId;
    public String payNo;
    public String tenantId;
    public String poolType;
    public LocalDateTime firstSeenAt;
    public LocalDateTime deadlineAt;
    public Integer queryCount;

    /** F04：渠道实收金额（分）；失败×成功补入账用。 */
    public Long channelAmount;
    public LocalDateTime lastQueryAt;
    public String status;
    public String handler;
    public String resolution;
    /** D-12：自动终态/人工处置理由码（AUTO_TIMEOUT 等）。 */
    public String reasonCode;
    public LocalDateTime closedAt;
}
