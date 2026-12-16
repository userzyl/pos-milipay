package com.pay.milipay.recon.repository.model;
import com.baomidou.mybatisplus.annotation.*; import java.time.*;
@TableName("recon_diff")
public class ReconDiffPO {
 @TableId(value="id",type=IdType.AUTO) public Long id; public Integer version;
 public LocalDateTime createdAt; public LocalDateTime updatedAt; public String createdBy; public String updatedBy; public String traceId;
 public String diffNo; public String tenantId; public String batchNo; public Integer roundNo; public String diffType;
 public String payNo; public String channelTradeNo; public Long platformAmount; public Long channelAmount; public Long delta;
 public String owner; public LocalDateTime deadlineAt; public String action; public String reasonCode;
 public String poolType; public String status; public String resolution; public String evidenceRef; public String handler;
 public LocalDateTime closedAt;
 /** P2-4：超时任务自动忽略标记与固定理由码（18T / 13 §6.5）。 */
 public Integer autoIgnored; public String ignoreReasonCode; public LocalDateTime handledAt;
 /** S08 / §11.3：五动作必填项与处置快照（V108）。 */
 public LocalDateTime holdExpectAt; public String writeoffOwner; public String ignoreReason;
 public String manualTicketNo; public String manualOwner;
 public String beforeJson; public String afterJson;
 /** S08：查单收敛联动标记（补单/状态不符/重复入账置 1）。 */
 public Integer linkageFlag; public String linkageDetail;
}
