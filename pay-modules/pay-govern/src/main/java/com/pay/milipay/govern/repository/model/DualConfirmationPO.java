package com.pay.milipay.govern.repository.model;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import java.time.LocalDateTime;

/** dual_confirmation（V72，M07）：真双人确认台账。 */
@TableName("dual_confirmation")
public class DualConfirmationPO {

    @TableId(value = "id", type = IdType.AUTO)
    public Long id;

    public Integer version;
    public LocalDateTime createdAt;
    public LocalDateTime updatedAt;
    public String createdBy;
    public String updatedBy;
    public String traceId;
    public String scene;
    public String bizKey;
    public String summary;
    public String initiator;
    public String initiatorSession;
    public String status;
    public String confirmer;
    public String confirmerSession;
    public LocalDateTime decidedAt;
    public LocalDateTime expireAt;
}
