package com.pay.milipay.route.repository.model;

/**
 * 服务商名下号源只读投影（P-SP-13）：仅归属与名称，不含成本/凭证。
 */
public class PartnerSourceRow {

    /** source_no */
    public String sourceNo;

    /** source_name */
    public String sourceName;

    /** channel_code */
    public String channelCode;

    /** status */
    public String status;

    /** owner_tenant_id */
    public String ownerTenantId;
}
