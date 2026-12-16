package com.pay.milipay.route.repository.model;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

/** source_reserve_pool 持久化对象（V63，§4.10.4 第 1090 行机动池）。 */
@TableName("source_reserve_pool")
public class SourceReservePoolPO {

    @TableId(value = "id", type = IdType.AUTO)
    public Long id;

    /** version */
    public Integer version;

    /** created_at */
    public java.time.LocalDateTime createdAt;

    /** updated_at */
    public java.time.LocalDateTime updatedAt;

    /** created_by */
    public String createdBy;

    /** updated_by */
    public String updatedBy;

    /** trace_id */
    public String traceId;

    /** source_no */
    public String sourceNo;

    /** total_quota_fen 号源总额度（分），渠道给的硬顶 */
    public Long totalQuotaFen;

    /** reserve_ratio_bp 机动比例基点；出厂 1000 = 10% */
    public Integer reserveRatioBp;
}
