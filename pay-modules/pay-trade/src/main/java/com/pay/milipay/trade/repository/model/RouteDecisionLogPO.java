package com.pay.milipay.trade.repository.model;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import java.time.LocalDateTime;

/** route_decision_log（26 T-36）：由 trade 与订单同事务写入，route 只返回 VO。 */
@TableName("route_decision_log")
public class RouteDecisionLogPO {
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
    public String candidatesJson;
    public String eliminatedJson;
    public String finalSourceNo;
    public Long costSnapshot;
    public String ruleVersion;
    public String weightVersion;
    public Integer elapsedMs;
    public LocalDateTime decidedAt;
}
