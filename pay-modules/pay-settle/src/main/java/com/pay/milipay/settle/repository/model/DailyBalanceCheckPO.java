package com.pay.milipay.settle.repository.model;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import java.time.LocalDate;
import java.time.LocalDateTime;

/** §10.1 每日余额巡检：期初 + 入账 − 出账 − 冻结 = 期末。 */
@TableName("daily_balance_check")
public class DailyBalanceCheckPO {
    @TableId(value = "id", type = IdType.AUTO)
    public Long id;
    public Integer version;
    public LocalDateTime createdAt;
    public LocalDateTime updatedAt;
    public String createdBy;
    public String updatedBy;
    public String traceId;
    public String checkNo;
    public String tenantId;
    public LocalDate checkDate;
    public String accountNo;
    public Long openingFen;
    public Long inflowFen;
    public Long outflowFen;
    public Long frozenDeltaFen;
    public Long closingFen;
    public Long expectedClosingFen;
    public Integer balanced;
    public String detail;
}
