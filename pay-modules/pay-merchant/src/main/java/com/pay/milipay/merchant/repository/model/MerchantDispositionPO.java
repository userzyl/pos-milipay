package com.pay.milipay.merchant.repository.model;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import java.time.LocalDateTime;

/**
 * disposition_record 只读投影（§6.9「限制新增」三档：MERCHANT / SOURCE / APP）。
 *
 * <p>该表由风险域写入（只增不改，到期靠 deadline）。商户域只读它做新增闸门，
 * 不写、不改、不删；写入仍归风险域。字段与风险域 PO 对齐但<b>不依赖其实现</b>。</p>
 */
@TableName("disposition_record")
public class MerchantDispositionPO {

    @TableId(value = "id", type = IdType.AUTO)
    public Long id;

    public Integer version;
    public LocalDateTime createdAt;
    public LocalDateTime updatedAt;
    public String createdBy;
    public String updatedBy;
    public String traceId;

    /** 处置单号。 */
    public String dispositionNo;

    /** 租户（商户号）。 */
    public String tenantId;

    /** 商户号。 */
    public String mchNo;

    /** 处置人。 */
    public String operator;

    /** 处置理由。 */
    public String reason;

    /** 处置期限；到期后该条自动失效。 */
    public LocalDateTime deadline;

    /** MERCHANT / SOURCE / APP。 */
    public String scope;

    /** 范围值：商户号 / 号源号 / 应用号。 */
    public String scopeValue;
}
