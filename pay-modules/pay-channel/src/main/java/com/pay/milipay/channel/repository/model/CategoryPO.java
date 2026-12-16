package com.pay.milipay.channel.repository.model;

import java.lang.Long;
import java.lang.Integer;
import java.time.LocalDateTime;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

/**
 * category 持久化对象（由已评审 DDL 生成）。
 * 字段与表列一一对应；金额为 long 分、费率为 int bp，禁止 double/BigDecimal 存金额。
 */
@TableName("category")
public class CategoryPO {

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

    /** category_code */
    public String categoryCode;

    /** category_name */
    public String categoryName;

    /** mcc */
    public String mcc;

    /** parent_code */
    public String parentCode;

    /** rate_floor */
    public Integer rateFloor;

    /** rate_cap */
    public Integer rateCap;

    /** limit_daily */
    public Long limitDaily;

    /** forbidden */
    public Integer forbidden;

    /** status */
    public String status;
}
