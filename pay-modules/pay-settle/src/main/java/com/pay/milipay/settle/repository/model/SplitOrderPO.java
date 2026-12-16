package com.pay.milipay.settle.repository.model;
import com.baomidou.mybatisplus.annotation.*; import java.time.*;
@TableName("split_order")
public class SplitOrderPO {
 @TableId(value="id",type=IdType.AUTO) public Long id; public Integer version;
 public LocalDateTime createdAt; public LocalDateTime updatedAt; public String createdBy; public String updatedBy; public String traceId;
 public String splitNo; public String outSplitNo; public String payNo; public String tenantId; public String receiverNo;
 public Long amount; public Integer ratioBp; public Long capSnapshot; public String status; public String channelSplitNo;
 public String reversedRef; public LocalDateTime appliedAt; public LocalDateTime finishedAt;
 /** F02：回退结果未知时的"回退中"标记；不改 status（裁决 2：不新增状态值）。 */
 public Integer reversePending; public String reverseChannelStatus; public Integer reverseAttempts;
}
