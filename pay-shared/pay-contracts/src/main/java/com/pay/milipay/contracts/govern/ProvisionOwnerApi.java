package com.pay.milipay.contracts.govern;

/**
 * §3.11.6 开通编排的主体验证端口。
 *
 * <p>{@code sp_profile}/{@code mch_profile}/{@code direct_profile}/{@code tenant_lifecycle}
 * 在 <b>tenant</b> 库（由治理域维护），而账号链在 <b>platform</b> 库（由身份域维护）。
 * 身份域不能直接写 tenant 库，否则两库边界被打穿，所以开通编排通过本端口操作主体侧。</p>
 *
 * <p>{@link #PROVISIONING} 是可观测中间态：主体已存在但还不允许登录。
 * 用它替代"伪装成同一事务"——回滚不掉的数据必须能被人看见，而不是静默留空壳。</p>
 */
public interface ProvisionOwnerApi {

    String CONTRACT_VERSION = "v1";

    /** 开通中（不可登录）。 */
    String PROVISIONING = "PROVISIONING";
    /** 开通完成（可登录）。 */
    String ACTIVE = "ACTIVE";

    /**
     * 建主体或把已存在的主体重置为 PROVISIONING（幂等）。
     *
     * @param ownerType SP / MCH / DIRECT
     * @param ownerNo   主体编号
     * @param tenantId  主体所属租户
     * @return 主体当前状态
     */
    String ensureOwnerProvisioning(String ownerType, String ownerNo, String tenantId);

    /** 主体状态；不存在返回 {@code null}。 */
    String ownerStatus(String ownerType, String ownerNo);

    /** 把主体置为 ACTIVE（开通五步全部成功后调用）。 */
    void markOwnerActive(String ownerType, String ownerNo, String operator);

    /** 该主体下已激活的管理员数量，用于校验"主体必有管理员"（§3.11.1）。 */
    long activeAdminCount(String tenantId);
}
