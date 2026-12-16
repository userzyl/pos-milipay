package com.pay.milipay.merchant.repository.model;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

/** sp_contract 持久化对象（由已评审 DDL 生成）；金额 long 分、费率 int bp。 */
@TableName("sp_contract")
public class SpContractPO {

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

    /** contract_no */
    public String contractNo;

    /** sp_no */
    public String spNo;

    /** tenant_id */
    public String tenantId;

    /** template_code */
    public String templateCode;

    /** contract_version */
    public String contractVersion;

    /** signed_at */
    public java.time.LocalDateTime signedAt;

    /** expire_at */
    public java.time.LocalDateTime expireAt;

    /** file_ref */
    public String fileRef;

    /** status */
    public String status;

    /** F06：合同最高商户费率（bp）；为空表示合同未录，禁止自助调价。 */
    public Integer maxRateBp;
}
