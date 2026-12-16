package com.pay.milipay.risk.repository.model;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

/** judicial_assist 持久化对象（已评审 DDL 生成）。 */
@TableName("judicial_assist")
public class JudicialAssistPO {
    @TableId(value="id", type=IdType.AUTO)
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

    /** assist_no */
    public String assistNo;

    /** hold_no */
    public String holdNo;

    /** requester */
    public String requester;

    /** doc_ref */
    public String docRef;

    /** scope */
    public String scope;

    /** executed_at */
    public java.time.LocalDateTime executedAt;

    /** executor1 */
    public String executor1;

    /** executor2 */
    public String executor2;

    /** result */
    public String result;

    /** record_ref */
    public String recordRef;
}
