package com.pay.milipay.trade.service.impl;

import com.pay.milipay.adapters.alipay.AlipayAdapter;
import com.pay.milipay.adapters.factory.ChannelAdapterFactory;
import com.pay.milipay.adapters.spi.AdapterNotReadyException;
import com.pay.milipay.adapters.spi.ChannelAdapter;
import com.pay.milipay.adapters.wxpay.WxPayAdapter;
import com.pay.milipay.common.error.BizException;
import com.pay.milipay.common.error.CommonErrorCode;
import com.pay.milipay.contracts.channel.ChannelApiConfigApi;
import com.pay.milipay.contracts.channel.ChannelCredentialApi;
import com.pay.milipay.contracts.channel.ChannelMerchantMappingApi;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 号源级适配器解析（§4.12.3 装配顺序）。
 *
 * <p>把「取凭证 → 取场景路径 → 造实例」三步收在一处，避免 {@code TradeOrderServiceImpl}
 * 继续膨胀，也避免调用方各自拼装时漏传 {@code source_no}（B-02 的根因就是这里传了 null）。</p>
 *
 * <p>降级策略仅限 local/dev：凭证服务未装配或号源无凭证时回落到进程内注册的适配器
 * （simulation 用）。sandbox/prod 无凭证一律抛 {@link AdapterNotReadyException}，
 * 由 trade 映射为"渠道配置错误"，不记为支付失败。</p>
 */
class SourceAdapterResolver {

    private static final Logger log = LoggerFactory.getLogger(SourceAdapterResolver.class);

    private static final String WXPAY = "WXPAY";
    private static final String ALIPAY = "ALIPAY";

    private final ChannelAdapterFactory factory;
    private final ChannelCredentialApi credentialApi;
    private final ChannelApiConfigApi apiConfigApi;
    private final ChannelMerchantMappingApi mappingApi;
    private final Map<String, ChannelAdapter> fallbackAdapters;

    /** 09 §11.5：支付宝沙箱网关可配置（pay.channel.alipay.sandbox-gateway），默认官方沙箱域名。 */
    private String alipaySandboxGateway = "https://openapi-sandbox.dl.alipaydev.com/gateway.do";

    /** M06：微信 API 主域名（pay.channel.wxpay.base-url），默认官方主域名。 */
    private String wxBaseUrl = "https://api.mch.weixin.qq.com";

    /** M06：支付宝生产网关（pay.channel.alipay.gateway），默认官方网关。 */
    private String alipayGateway = "https://openapi.alipay.com/gateway.do";

    SourceAdapterResolver(ChannelAdapterFactory factory, ChannelCredentialApi credentialApi,
                          ChannelApiConfigApi apiConfigApi, Map<String, ChannelAdapter> fallbackAdapters) {
        this(factory, credentialApi, apiConfigApi, null, fallbackAdapters);
    }

    SourceAdapterResolver(ChannelAdapterFactory factory, ChannelCredentialApi credentialApi,
                          ChannelApiConfigApi apiConfigApi,
                          ChannelMerchantMappingApi mappingApi,
                          Map<String, ChannelAdapter> fallbackAdapters) {
        this.factory = factory;
        this.credentialApi = credentialApi;
        this.apiConfigApi = apiConfigApi;
        this.mappingApi = mappingApi;
        this.fallbackAdapters = fallbackAdapters == null ? Map.of() : Map.copyOf(fallbackAdapters);
    }

    /** 注入可配置沙箱网关（Spring 装配点调用）；空值保留默认，不影响直构（测试/local）路径。 */
    void setAlipaySandboxGateway(String gateway) {
        if (gateway != null && !gateway.isBlank()) {
            this.alipaySandboxGateway = gateway.trim();
        }
    }

    /** M06：注入微信主域名/支付宝生产网关；空值保留默认。 */
    void setGateways(String wxBaseUrl, String alipayGateway, String alipaySandboxGateway) {
        if (wxBaseUrl != null && !wxBaseUrl.isBlank()) {
            this.wxBaseUrl = wxBaseUrl.trim();
        }
        if (alipayGateway != null && !alipayGateway.isBlank()) {
            this.alipayGateway = alipayGateway.trim();
        }
        setAlipaySandboxGateway(alipaySandboxGateway);
    }

    /**
     * M03：校验付款人 openid 所属 AppID 与号源 AppID 配套（服务商模式 sp_appid/sub_appid 二选一）。
     */
    void validatePayerAppId(String channelCode, String sourceOwnerTenantId, String sourceNo,
                            String openIdAppId) {
        if (!WXPAY.equalsIgnoreCase(channelCode == null ? "" : channelCode.trim())
                || openIdAppId == null || openIdAppId.isBlank()) {
            return;
        }
        if (credentialApi == null || sourceNo == null || sourceNo.isBlank()) {
            return;
        }
        Optional<ChannelCredentialApi.CredentialSnapshot> snapshot =
                credentialApi.activeCredential(sourceOwnerTenantId, sourceNo);
        if (snapshot.isEmpty()) {
            throw new AdapterNotReadyException("号源无生效凭证: " + sourceNo);
        }
        String spAppId = snapshot.get().spAppId();
        String subAppId = snapshot.get().subAppId();
        boolean matches = openIdAppId.equals(spAppId) || openIdAppId.equals(subAppId);
        if (!matches) {
            // M03 P2：取值不匹配属于"参数非法"（PARAM_INVALID），不是"缺参"（PARAM_MISSING）。
            // 13 号文档错误码对照待同步（属别簇文档，此处仅改代码）。
            throw new BizException(CommonErrorCode.PARAM_INVALID,
                    "appid 与 openid 不匹配");
        }
    }

    /** 该渠道是否具备任何可用装配路径；用于下单前置判"渠道未开通"。 */
    boolean supports(String channelCode) {        if (channelCode == null) {
            return false;
        }
        String channel = channelCode.trim().toUpperCase(Locale.ROOT);
        return credentialApi != null || fallbackAdapters.containsKey(channel);
    }

    /**
     * 解析本次下单要用的适配器。
     *
     * @param channelCode         路由决策回填的渠道
     * @param sourceOwnerTenantId 号源归属租户（凭证登记租户，不是商户租户）
     * @param sourceNo            路由选中的号源；credentialApi 可用时不得为空
     * @return 适配器实例
     * @throws AdapterNotReadyException 无凭证且无回落
     */
    ChannelAdapter resolve(String channelCode, String sourceOwnerTenantId, String sourceNo) {
        return resolve(channelCode, sourceOwnerTenantId, sourceNo, null, null);
    }

    /**
     * P-D1：按号源 + 商户级映射装配。台账存在时，子商户号 / 子 AppID / 支付宝令牌取台账；
     * 无台账行时回落号源凭证（过渡期，F14④ 与 P-D3 合入前的存量数据）。
     */
    ChannelAdapter resolve(String channelCode, String sourceOwnerTenantId, String sourceNo,
                           String mchNo, String mchTenantId) {
        String channel = channelCode == null ? "" : channelCode.trim().toUpperCase(Locale.ROOT);
        if (credentialApi != null && sourceNo != null && !sourceNo.isBlank()) {
            Optional<ChannelCredentialApi.CredentialSnapshot> snapshot =
                    credentialApi.activeCredential(sourceOwnerTenantId, sourceNo);
            if (snapshot.isPresent()) {
                ChannelMerchantMappingApi.MappingSnapshot mapping = mappingOf(
                        mchTenantId, mchNo, channel, sourceNo);
                return factory.create(spec(channel, snapshot.get(), sourceOwnerTenantId, sourceNo,
                        mapping, mchNo));
            }
            log.warn("no active credential tenant={} source={} channel={}", sourceOwnerTenantId, sourceNo, channel);
            throw new AdapterNotReadyException("号源无生效凭证: " + sourceNo);
        }
        ChannelAdapter fallback = fallbackAdapters.get(channel);
        if (fallback == null) {
            throw new AdapterNotReadyException("渠道适配器未注册: " + channel);
        }
        return fallback;
    }

    private ChannelMerchantMappingApi.MappingSnapshot mappingOf(String mchTenantId, String mchNo,
                                                                 String channel, String sourceNo) {
        if (mappingApi == null || mchNo == null || mchNo.isBlank()
                || sourceNo == null || sourceNo.isBlank()) {
            return null;
        }
        String tenantId = mchTenantId == null || mchTenantId.isBlank() ? mchNo : mchTenantId;
        return mappingApi.findActive(tenantId, mchNo, channel, sourceNo).orElse(null);
    }

    private ChannelAdapterFactory.AdapterSpec spec(String channel,
                                                   ChannelCredentialApi.CredentialSnapshot snapshot,
                                                   String sourceOwnerTenantId, String sourceNo) {
        return spec(channel, snapshot, sourceOwnerTenantId, sourceNo, null, null);
    }

    /** 从凭证快照与商户级台账构造工厂入参；场景路径按 partnerMode 取对应模式。 */
    private ChannelAdapterFactory.AdapterSpec spec(String channel,
                                                   ChannelCredentialApi.CredentialSnapshot snapshot,
                                                   String sourceOwnerTenantId, String sourceNo,
                                                   ChannelMerchantMappingApi.MappingSnapshot mapping,
                                                   String principalKey) {
        boolean partner = snapshot.partnerMode();
        // P-D1：商户级身份优先取台账；无台账回退号源凭证（过渡期）。
        // P1-8 留痕：此回落必须发生在 TradeOrderServiceImpl.assertMappingConsistent 的
        // "显式存量回退校验"（subMchId 非空且 ≠ spMchId）之后，不允许静默通过。
        if (mapping == null || !notBlank(mapping.channelMerchantId())) {
            log.warn("mapping missing, fallback to credential subMchId source={} channel={} principal={}",
                    sourceNo, channel, principalKey);
        }
        String subMchId = mapping != null && notBlank(mapping.channelMerchantId())
                ? mapping.channelMerchantId() : snapshot.subMchId();
        String subAppId = mapping != null && notBlank(mapping.subAppid())
                ? mapping.subAppid() : snapshot.subAppId();
        String appAuthToken = mapping != null && notBlank(mapping.appAuthToken())
                ? mapping.appAuthToken() : snapshot.appAuthToken();
        String mode = partner ? ChannelApiConfigApi.MODE_PARTNER : ChannelApiConfigApi.MODE_DIRECT;
        ChannelAdapterFactory.ScenePaths paths = scenePaths(channel, mode);
        Map<String, String> activePaths = partner ? paths.partnerPaths() : paths.directPaths();
        // M06：模式随凭证环境切换；非生产不得装配成 PROD。
        String env = snapshot.env() == null ? "PROD" : snapshot.env().toUpperCase(Locale.ROOT);
        boolean sandbox = "SANDBOX".equals(env);
        boolean local = "LOCAL".equals(env);
        if (WXPAY.equals(channel)) {
            WxPayAdapter.Config config = new WxPayAdapter.Config(
                    sandbox ? WxPayAdapter.Mode.SANDBOX
                            : local ? WxPayAdapter.Mode.SIMULATION : WxPayAdapter.Mode.PROD,
                    snapshot.spAppId() == null ? snapshot.appId() : snapshot.spAppId(),
                    snapshot.spMchId() == null ? null : snapshot.spMchId(),
                    snapshot.serialNo(), snapshot.privateKeyPem(), snapshot.apiV3Key(),
                    wxBaseUrl, activePaths,
                    partner ? new WxPayAdapter.PartnerCredential(snapshot.spMchId(),
                            subMchId, snapshot.spAppId(), subAppId) : null,
                    snapshot.publicKeyPem(), null,
                    snapshot.v2ApiKey(), snapshot.clientCertPem(), null);
            return new ChannelAdapterFactory.AdapterSpec(snapshot.tenantId(), sourceNo, channel,
                    snapshot.credentialVersion(), partner, config, null, paths, null, principalKey);
        }
        if (ALIPAY.equals(channel)) {
            // F15 阶段 1：服务商代调用必须有授权令牌，缺失不装配
            if (partner && (appAuthToken == null || appAuthToken.isBlank())) {
                throw new AdapterNotReadyException("ALIPAY: app_auth_token required");
            }
            AlipayAdapter.Config config = new AlipayAdapter.Config(
                    sandbox ? AlipayAdapter.Mode.SANDBOX
                            : local ? AlipayAdapter.Mode.SIMULATION : AlipayAdapter.Mode.PROD,
                    snapshot.appId(), snapshot.privateKeyPem(), snapshot.publicKeyPem(),
                    sandbox ? alipaySandboxGateway : alipayGateway,
                    activePaths, appAuthToken, snapshot.signMode(),
                    snapshot.appCertSn(), snapshot.rootCertSn(),
                    snapshot.alipayPublicCertPem(), partner);
            return new ChannelAdapterFactory.AdapterSpec(snapshot.tenantId(), sourceNo, channel,
                    snapshot.credentialVersion(), partner, null, config, paths, null, principalKey);
        }
        // 银联/数币骨架：能力位为空集，路由侧已淘汰；走到这里说明路由配置有误
        return new ChannelAdapterFactory.AdapterSpec(sourceOwnerTenantId, sourceNo, channel,
                snapshot.credentialVersion(), partner, null, null, paths, null, principalKey);
    }

    private ChannelAdapterFactory.ScenePaths scenePaths(String channel, String mode) {
        if (apiConfigApi == null) {
            return ChannelAdapterFactory.ScenePaths.empty();
        }
        Map<String, String> direct = toSceneMap(apiConfigApi.endpoints(channel, ChannelApiConfigApi.MODE_DIRECT));
        Map<String, String> partner = toSceneMap(apiConfigApi.endpoints(channel, mode));
        return new ChannelAdapterFactory.ScenePaths(direct, partner);
    }

    private static Map<String, String> toSceneMap(java.util.List<ChannelApiConfigApi.Endpoint> endpoints) {
        Map<String, String> result = new LinkedHashMap<>();
        if (endpoints == null) {
            return result;
        }
        for (ChannelApiConfigApi.Endpoint endpoint : endpoints) {
            if (endpoint != null && endpoint.sceneCode() != null && endpoint.apiPath() != null) {
                result.put(endpoint.sceneCode().toUpperCase(Locale.ROOT), endpoint.apiPath());
            }
        }
        return result;
    }

    private static boolean notBlank(String value) {
        return value != null && !value.isBlank();
    }
}
