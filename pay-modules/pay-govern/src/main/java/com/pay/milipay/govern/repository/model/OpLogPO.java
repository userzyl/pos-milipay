package com.pay.milipay.govern.repository.model;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import java.time.LocalDateTime;

/**
 * op_log（26；V54 增哈希链）。
 *
 * <p><b>只增不改</b>：仓储不得暴露 update/delete；哈希链让"偷偷改一行"可被校验发现。</p>
 */
@TableName("op_log")
public class OpLogPO {

    @TableId(value = "id", type = IdType.AUTO)
    public Long id;
    public Integer version;
    public LocalDateTime updatedAt;
    public String createdBy;
    public String updatedBy;
    public Long logNo;
    public String operator;
    public String tenantId;
    public String module;
    public String action;
    public String targetRef;
    public String beforeJson;
    public String afterJson;
    public Integer actAs;
    public String actAsTenant;
    public String traceId;
    public String prevHash;
    public String currHash;
    public LocalDateTime createdAt;
}
