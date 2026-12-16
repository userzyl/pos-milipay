package com.pay.milipay.contracts.channel;

import java.time.LocalDateTime;
import java.util.Map;
import java.util.Optional;

/**
 * 号源级凭证契约（§4.12.2 / §4.12.3）。
 *
 * <p>装配顺序唯一路径：路由选中 {@code source_no} → 取该号源 ACTIVE 凭证版本
 * （缓存 key = {@code tenant_id|source_no|version}）→ 按 {@code channel_code} 取 SPI 实现
 * → 用该号源凭证构造适配器实例（不得用全局单例）→ 调场景方法。</p>
 *
 * <p>四条禁止：禁止按 channel_code 取全局凭证；禁止适配器实例跨号源复用；
 * 禁止把凭证放进线程变量后跨请求复用；禁止在路由决策日志里记录凭证。</p>
 */
public interface ChannelCredentialApi {

    /**
     * 凭证快照。仅在本接口与适配器之间流转，**不得**序列化到响应或日志。
     *
     * <p>各渠道字段互斥：微信填 {@code spMchId/subMchId/spAppId/subAppId/apiV3Key}，
     * 支付宝填 {@code appId/appAuthToken}，银联/数币按各自字段；未用字段为 null。</p>
     */
    record CredentialSnapshot(String tenantId, String sourceNo, String channelCode,
                              String credentialVersion, boolean partnerMode,
                              String spMchId,
                              /**
                               * 已弃用（P-D1）：商户级身份/令牌已迁移到台账，
                               * 新代码请从 {@link ChannelMerchantMappingApi#findActive} 的
                               * MappingSnapshot 取 {@code channelMerchantId}；本字段仅为
                               * 存量无台账行时的过渡回落（回落必须显式留痕）。
                               */
                              @Deprecated String subMchId, String spAppId, String subAppId,
                              String appId,
                              /**
                               * 已弃用（P-D1）：支付宝授权令牌已迁移到台账，
                               * 新代码请从 {@link ChannelMerchantMappingApi#findActive} 的
                               * MappingSnapshot 取 {@code appAuthToken}；本字段仅为
                               * 存量无台账行时的过渡回落（回落必须显式留痕）。
                               */
                              @Deprecated String appAuthToken, String apiV3Key,
                              String privateKeyPem, String publicKeyPem,
                              String appCertSn, String rootCertSn, String serialNo,
                              LocalDateTime expireAt, String env, String wxPublicKeyId,
                              String signMode, String appPublicCertPem,
                              String alipayPublicCertPem, String alipayRootCertPem,
                              String v2ApiKey, String clientCertPem) {

        /** 兼容 F16 的 24 参构造：无微信 APIv2 凭证（S13 前）。 */
        public CredentialSnapshot(String tenantId, String sourceNo, String channelCode,
                                  String credentialVersion, boolean partnerMode,
                                  String spMchId, String subMchId, String spAppId, String subAppId,
                                  String appId, String appAuthToken, String apiV3Key,
                                  String privateKeyPem, String publicKeyPem,
                                  String appCertSn, String rootCertSn, String serialNo,
                                  LocalDateTime expireAt, String env, String wxPublicKeyId,
                                  String signMode, String appPublicCertPem,
                                  String alipayPublicCertPem, String alipayRootCertPem) {
            this(tenantId, sourceNo, channelCode, credentialVersion, partnerMode, spMchId,
                    subMchId, spAppId, subAppId, appId, appAuthToken, apiV3Key, privateKeyPem,
                    publicKeyPem, appCertSn, rootCertSn, serialNo, expireAt, env, wxPublicKeyId,
                    signMode, appPublicCertPem, alipayPublicCertPem, alipayRootCertPem, null, null);
        }

        /** 兼容旧构造：未带环境的凭证按 PROD（M06）。 */
        public CredentialSnapshot(String tenantId, String sourceNo, String channelCode,
                                  String credentialVersion, boolean partnerMode,
                                  String spMchId, String subMchId, String spAppId, String subAppId,
                                  String appId, String appAuthToken, String apiV3Key,
                                  String privateKeyPem, String publicKeyPem,
                                  String appCertSn, String rootCertSn, String serialNo,
                                  LocalDateTime expireAt) {
            this(tenantId, sourceNo, channelCode, credentialVersion, partnerMode, spMchId,
                    subMchId, spAppId, subAppId, appId, appAuthToken, apiV3Key, privateKeyPem,
                    publicKeyPem, appCertSn, rootCertSn, serialNo, expireAt, "PROD", null, null,
                    null, null, null);
        }

        /** 兼容带 env 的构造（M06）。 */
        public CredentialSnapshot(String tenantId, String sourceNo, String channelCode,
                                  String credentialVersion, boolean partnerMode,
                                  String spMchId, String subMchId, String spAppId, String subAppId,
                                  String appId, String appAuthToken, String apiV3Key,
                                  String privateKeyPem, String publicKeyPem,
                                  String appCertSn, String rootCertSn, String serialNo,
                                  LocalDateTime expireAt, String env) {
            this(tenantId, sourceNo, channelCode, credentialVersion, partnerMode, spMchId,
                    subMchId, spAppId, subAppId, appId, appAuthToken, apiV3Key, privateKeyPem,
                    publicKeyPem, appCertSn, rootCertSn, serialNo, expireAt, env, null, null,
                    null, null, null);
        }

        /** 兼容 M03 构造：不带支付宝三张证书（F16）。 */
        public CredentialSnapshot(String tenantId, String sourceNo, String channelCode,
                                  String credentialVersion, boolean partnerMode,
                                  String spMchId, String subMchId, String spAppId, String subAppId,
                                  String appId, String appAuthToken, String apiV3Key,
                                  String privateKeyPem, String publicKeyPem,
                                  String appCertSn, String rootCertSn, String serialNo,
                                  LocalDateTime expireAt, String env, String wxPublicKeyId,
                                  String signMode) {
            this(tenantId, sourceNo, channelCode, credentialVersion, partnerMode, spMchId,
                    subMchId, spAppId, subAppId, appId, appAuthToken, apiV3Key, privateKeyPem,
                    publicKeyPem, appCertSn, rootCertSn, serialNo, expireAt, env, wxPublicKeyId,
                    signMode, null, null, null);
        }
    }

    /** 对外的展示视图：不含任何密文与明文密钥，只有末 4 位、到期日与状态。 */
    record CredentialView(String sourceNo, String channelCode, String credentialVersion,
                          String status, boolean partnerMode, String serialNoTail,
                          LocalDateTime expireAt, LocalDateTime effectiveFrom,
                          LocalDateTime retiredAt, String approvedBy, String opNo) {
    }

    /** 新建/轮换凭证的入参。密钥明文只在本次请求内存中存在，立即加密落库。 */
    record RotateCommand(String tenantId, String sourceNo, String channelCode,
                         String spMchId, String subMchId, String spAppId, String subAppId,
                         String appId, String appAuthToken, String apiV3Key,
                         String privateKeyPem, String publicKeyPem,
                         String appCertSn, String rootCertSn, String serialNo,
                         Boolean partnerMode, LocalDateTime expireAt, LocalDateTime effectiveFrom,
                         String approvedBy, String opNo, String remark, String env,
                         String wxPublicKeyId, String signMode, String appPublicCertPem,
                         String alipayPublicCertPem, String alipayRootCertPem,
                         String v2ApiKey, String clientCertPem) {

        /** 兼容 F16 的 27 参构造：无微信 APIv2 凭证（S13 前）。 */
        public RotateCommand(String tenantId, String sourceNo, String channelCode,
                             String spMchId, String subMchId, String spAppId, String subAppId,
                             String appId, String appAuthToken, String apiV3Key,
                             String privateKeyPem, String publicKeyPem,
                             String appCertSn, String rootCertSn, String serialNo,
                             Boolean partnerMode, LocalDateTime expireAt, LocalDateTime effectiveFrom,
                             String approvedBy, String opNo, String remark, String env,
                             String wxPublicKeyId, String signMode, String appPublicCertPem,
                             String alipayPublicCertPem, String alipayRootCertPem) {
            this(tenantId, sourceNo, channelCode, spMchId, subMchId, spAppId, subAppId,
                    appId, appAuthToken, apiV3Key, privateKeyPem, publicKeyPem, appCertSn,
                    rootCertSn, serialNo, partnerMode, expireAt, effectiveFrom, approvedBy,
                    opNo, remark, env, wxPublicKeyId, signMode, appPublicCertPem,
                    alipayPublicCertPem, alipayRootCertPem, null, null);
        }

        /** 兼容旧构造：未带环境的录入按 PROD。 */
        public RotateCommand(String tenantId, String sourceNo, String channelCode,
                             String spMchId, String subMchId, String spAppId, String subAppId,
                             String appId, String appAuthToken, String apiV3Key,
                             String privateKeyPem, String publicKeyPem,
                             String appCertSn, String rootCertSn, String serialNo,
                             Boolean partnerMode, LocalDateTime expireAt, LocalDateTime effectiveFrom,
                             String approvedBy, String opNo, String remark) {
            this(tenantId, sourceNo, channelCode, spMchId, subMchId, spAppId, subAppId,
                    appId, appAuthToken, apiV3Key, privateKeyPem, publicKeyPem, appCertSn,
                    rootCertSn, serialNo, partnerMode, expireAt, effectiveFrom, approvedBy,
                    opNo, remark, null, null, null, null, null, null);
        }

        /** 兼容带 env 的构造（M06）。 */
        public RotateCommand(String tenantId, String sourceNo, String channelCode,
                             String spMchId, String subMchId, String spAppId, String subAppId,
                             String appId, String appAuthToken, String apiV3Key,
                             String privateKeyPem, String publicKeyPem,
                             String appCertSn, String rootCertSn, String serialNo,
                             Boolean partnerMode, LocalDateTime expireAt, LocalDateTime effectiveFrom,
                             String approvedBy, String opNo, String remark, String env) {
            this(tenantId, sourceNo, channelCode, spMchId, subMchId, spAppId, subAppId,
                    appId, appAuthToken, apiV3Key, privateKeyPem, publicKeyPem, appCertSn,
                    rootCertSn, serialNo, partnerMode, expireAt, effectiveFrom, approvedBy,
                    opNo, remark, env, null, null, null, null, null);
        }

        /** 兼容 M03 构造：不带支付宝三张证书（F16）。 */
        public RotateCommand(String tenantId, String sourceNo, String channelCode,
                             String spMchId, String subMchId, String spAppId, String subAppId,
                             String appId, String appAuthToken, String apiV3Key,
                             String privateKeyPem, String publicKeyPem,
                             String appCertSn, String rootCertSn, String serialNo,
                             Boolean partnerMode, LocalDateTime expireAt, LocalDateTime effectiveFrom,
                             String approvedBy, String opNo, String remark, String env,
                             String wxPublicKeyId, String signMode) {
            this(tenantId, sourceNo, channelCode, spMchId, subMchId, spAppId, subAppId,
                    appId, appAuthToken, apiV3Key, privateKeyPem, publicKeyPem, appCertSn,
                    rootCertSn, serialNo, partnerMode, expireAt, effectiveFrom, approvedBy,
                    opNo, remark, env, wxPublicKeyId, signMode, null, null, null);
        }
    }

    /**
     * 取该号源当前 ACTIVE 凭证（已解密）。
     *
     * @param tenantId 租户；与号源归属不一致返回 empty
     * @param sourceNo 号源标识
     * @return 已解密快照；无生效凭证返回 empty（调用方必须拒绝下单，不得回落全局凭证）
     */
    Optional<CredentialSnapshot> activeCredential(String tenantId, String sourceNo);

    /** 取指定版本（含 RETIRED），供重放与审计核对；用于"当时用的哪套凭证"这类追溯。 */
    Optional<CredentialSnapshot> credentialByVersion(String tenantId, String sourceNo,
                                                      String credentialVersion);

    /** 轮换：新版本先落 PENDING，切流时置 ACTIVE 并把旧版本置 RETIRED（保留 180 天）。 */
    CredentialView rotate(RotateCommand command);

    /** 切流：把指定版本置 ACTIVE，其余非 RETIRED 置 RETIRED。 */
    CredentialView activate(String tenantId, String sourceNo, String credentialVersion);

    /** 号源全部凭证版本（展示用，不含密文）。 */
    java.util.List<CredentialView> listBySource(String tenantId, String sourceNo);

    /** 主动失效某号源的凭证缓存；轮换后必须调用，不靠 TTL 过期。 */
    void evict(String tenantId, String sourceNo, String credentialVersion);

    /**
     * 渠道凭证字段名白名单，用于响应裁剪自检：任何接口响应不得出现这些字段名（§4.12.5 第 5 问）。
     */
    static Map<String, java.util.Set<String>> forbiddenFieldNames() {
        return Map.of(
                "WXPAY", java.util.Set.of("private_key", "api_v3_key", "apiV3Key", "privateKeyPem",
                        "v2_api_key", "v2ApiKey", "client_cert", "clientCertPem"),
                "ALIPAY", java.util.Set.of("private_key", "app_auth_token", "appAuthToken",
                        "privateKeyPem", "appCertSn", "rootCertSn"));
    }
}
