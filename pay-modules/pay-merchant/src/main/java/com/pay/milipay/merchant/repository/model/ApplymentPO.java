package com.pay.milipay.merchant.repository.model;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

/** applyment 持久化对象（由已评审 DDL 生成）；金额 long 分、费率 int bp。 */
@TableName("applyment")
public class ApplymentPO {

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

    /** apply_no */
    public String applyNo;

    /** tenant_id */
    public String tenantId;

    /** mch_no */
    public String mchNo;

    /** sp_no */
    public String spNo;

    /** channel_code */
    public String channelCode;

    /** source_no */
    public String sourceNo;

    /** entry_mode */
    public String entryMode;

    /** entry_mode_evid */
    public String entryModeEvid;

    /** step */
    public String step;

    /** report_status */
    public String reportStatus;

    /** supplement_cnt */
    public Integer supplementCnt;

    /** status */
    public String status;

    /** submitted_at */
    public java.time.LocalDateTime submittedAt;

    /** approved_at */
    public java.time.LocalDateTime approvedAt;

    /** channel_reject_reason */
    public String channelRejectReason;

    /** platform_explain */
    public String platformExplain;

    /** reject_reason */
    public String rejectReason;

    /** operator */
    public String operator;

    // ---- P-D3：渠道进件回执（租户库 v15） ----
    /** 微信 business_code；驳回重提沿用同一编号。 */
    public String businessCode;
    /** 渠道申请单号。 */
    public String channelApplymentId;
    /** 渠道原始状态码（APPLYMENT_STATE_*）。 */
    public String channelApplyState;
    /** 渠道状态说明。 */
    public String channelStateMsg;
    /** 签约链接（密文）。 */
    public String signUrlCipher;
    /** 驳回明细 JSON（field/field_name/reject_reason 原文）。 */
    public String auditDetailJson;
    /** 渠道子商户号（密文）；仅 FINISHED 且返回时写入。 */
    public String subMchidCipher;
    /** 渠道回执到达时刻。 */
    public java.time.LocalDateTime channelReceiptAt;
    /** 轮询次数。 */
    public Integer pollCnt;
    /** 下次轮询时刻。 */
    public java.time.LocalDateTime nextPollAt;

    // ---- S04 / W18：进件资料数据源补列（租户库 v18），缺值留空不编造 ----
    /** 主体类型（W18 organization_type）。 */
    public String organizationType;
    /** 法人证件类型。 */
    public String idDocType;
    /** 法人证件号码（密文）。 */
    public String idDocNumberCipher;
    /** 法人证件有效期起。 */
    public java.time.LocalDateTime idDocValidFrom;
    /** 法人证件有效期止（长期填 9999-12-31）。 */
    public java.time.LocalDateTime idDocValidTo;
    /** 法人证件影像 media_id（密文）。 */
    public String idDocMediaCipher;
    /** 联系人姓名。 */
    public String contactName;
    /** 联系人手机（密文）。 */
    public String contactPhoneCipher;
    /** 联系人邮箱（密文）。 */
    public String contactEmailCipher;
    /** 门店名称。 */
    public String storeName;
    /** 门店地址。 */
    public String storeAddress;
    /** 门店影像 media_id（密文）。 */
    public String storeMediaCipher;
    /** 客服电话。 */
    public String servicePhone;
    /** 开户行省市编码。 */
    public String bankAddressCode;
    /** 开户支行。 */
    public String bankBranchId;
    /** 账户类型（W18 bank_account_type）。 */
    public String bankAccountType;

    // ---- S04 / §6.5：防重四要素（SHA-256，不落明文） ----
    /** 统一社会信用代码哈希。 */
    public String creditCodeHash;
    /** 法定代表人证件号哈希。 */
    public String legalIdHash;
}
