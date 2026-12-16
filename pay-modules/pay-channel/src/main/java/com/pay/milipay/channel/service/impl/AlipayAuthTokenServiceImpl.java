package com.pay.milipay.channel.service.impl;

import com.pay.milipay.channel.repository.ChannelAuthRequestRepository;
import com.pay.milipay.channel.repository.ChannelMerchantMappingRepository;
import com.pay.milipay.channel.repository.model.ChannelAuthRequestPO;
import com.pay.milipay.channel.repository.model.ChannelMerchantMappingPO;
import com.pay.milipay.common.error.BizException;
import com.pay.milipay.common.error.CommonErrorCode;
import com.pay.milipay.contracts.channel.AlipayAuthTokenApi;
import com.pay.milipay.crypto.SecretCipher;
import com.pay.milipay.adapters.alipay.AlipayAdapter;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.Map;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * F15 阶段 2：支付宝授权令牌生命周期。
 *
 * <p>官方口径：{@code app_auth_token} 永久有效、{@code expires_in} 已作废、刷新令牌按
 * {@code re_expires_in}；刷新会使旧令牌立即失效，因此**只允许人工刷新**（A02/A04）。
 * P1-24 ①：官方 {@code alipay.open.auth.token.app} 换取已接入（{@link #exchange}），
 * 换取成功后走 {@link #completeRequest} 同一套落库；人工端点保留为兜底。</p>
 *
 * <p><b>N7 未核实</b>：授权/解除授权**通知事件**的事件名与验签入口官方未核实，
 * 按官方核实规则本轮不实现通知监听，待 N7 官方核实后补充（09 §4.1：不得凭记忆写）。</p>
 */
@Service
@ConditionalOnProperty(prefix = "pay.channel", name = "enabled", havingValue = "true")
public class AlipayAuthTokenServiceImpl implements AlipayAuthTokenApi {

    private static final String ALIPAY = "ALIPAY";
    private static final String VALID = "VALID";
    private static final String REVOKED = "REVOKED";

    private final ChannelAuthRequestRepository requestRepository;
    private final ChannelMerchantMappingRepository mappingRepository;
    private final SecretCipher secretCipher;
    private final String authUrl;
    private final String appId;
    // P1-24 ①：官方换取（alipay.open.auth.token.app）所需平台应用凭证；
    // 缺失时 exchange 明确拒绝（ADAPTER_NOT_READY），人工登记端点兜底，不伪造成功。
    private final String gateway;
    private final String privateKeyPem;
    private final String alipayPublicKeyPem;
    private final String signMode;
    private final String appCertSn;
    private final String rootCertSn;
    private final String alipayPublicCertPem;
    private final AlipayAdapter.Mode exchangeMode;

    public AlipayAuthTokenServiceImpl(
            ChannelAuthRequestRepository requestRepository,
            ChannelMerchantMappingRepository mappingRepository,
            SecretCipher secretCipher,
            @Value("${pay.channel.alipay.auth-url:https://openauth.alipay.com/oauth2/appToAppAuth.htm}")
            String authUrl,
            @Value("${pay.channel.alipay.app-id:}") String appId,
            @Value("${pay.channel.alipay.gateway:}") String gateway,
            @Value("${pay.channel.alipay.private-key:}") String privateKeyPem,
            @Value("${pay.channel.alipay.alipay-public-key:}") String alipayPublicKeyPem,
            @Value("${pay.channel.alipay.sign-mode:PUBLIC_KEY}") String signMode,
            @Value("${pay.channel.alipay.app-cert-sn:}") String appCertSn,
            @Value("${pay.channel.alipay.root-cert-sn:}") String rootCertSn,
            @Value("${pay.channel.alipay.alipay-public-cert:}") String alipayPublicCertPem,
            @Value("${pay.channel.alipay.exchange-mode:SANDBOX}") String exchangeMode) {
        this.requestRepository = requestRepository;
        this.mappingRepository = mappingRepository;
        this.secretCipher = secretCipher;
        this.authUrl = authUrl;
        this.appId = appId;
        this.gateway = gateway;
        this.privateKeyPem = privateKeyPem;
        this.alipayPublicKeyPem = alipayPublicKeyPem;
        this.signMode = signMode;
        this.appCertSn = appCertSn;
        this.rootCertSn = rootCertSn;
        this.alipayPublicCertPem = alipayPublicCertPem;
        this.exchangeMode = AlipayAdapter.Mode.valueOf(
                exchangeMode == null || exchangeMode.isBlank()
                        ? "SANDBOX" : exchangeMode.trim().toUpperCase());
    }

    @Override
    @Transactional
    public AuthRequestView createRequest(String tenantId, String mchNo, String spNo,
                                         String sourceNo, String redirectUri) {
        if (isBlank(tenantId) || isBlank(mchNo) || isBlank(sourceNo) || isBlank(redirectUri)) {
            throw new BizException(CommonErrorCode.PARAM_MISSING,
                    "租户、商户、号源、回调地址不能为空");
        }
        String requestNo = "AR" + UUID.randomUUID().toString().replace("-", "");
        ChannelAuthRequestPO po = new ChannelAuthRequestPO();
        po.tenantId = tenantId;
        po.mchNo = mchNo;
        po.spNo = isBlank(spNo) ? "0" : spNo;
        po.channelCode = ALIPAY;
        po.sourceNo = sourceNo;
        po.authRequestNo = requestNo;
        po.redirectUri = redirectUri;
        po.status = "PENDING";
        po.expireAt = LocalDateTime.now().plusHours(24);
        requestRepository.insert(po);
        String url = authUrl + (authUrl.contains("?") ? "&" : "?")
                + "app_id=" + encode(appId)
                + "&redirect_uri=" + encode(redirectUri)
                + "&state=" + requestNo;
        return new AuthRequestView(requestNo, url, po.expireAt);
    }

    @Override
    @Transactional
    public void completeRequest(String tenantId, String authRequestNo, String appAuthToken,
                                String appRefreshToken, String authAppId, Long reExpiresInSeconds) {
        ChannelAuthRequestPO request = requestRepository.selectByRequestNo(tenantId, authRequestNo);
        if (request == null) {
            throw new BizException(CommonErrorCode.RESOURCE_NOT_FOUND, "授权请求不存在");
        }
        if (request.expireAt != null && request.expireAt.isBefore(LocalDateTime.now())) {
            request.status = "EXPIRED";
            requestRepository.updateById(request);
            throw new BizException(CommonErrorCode.PARAM_MISSING, "授权码已过期（24 小时）");
        }
        request.status = "EXCHANGED";
        request.appAuthCodeCipher = null;
        requestRepository.updateById(request);
        saveToken(request.tenantId, request.mchNo, request.sourceNo, appAuthToken,
                appRefreshToken, authAppId, reExpiresInSeconds);
    }

    /**
     * P1-24 ①：官方换取——{@code alipay.open.auth.token.app}（grant_type=authorization_code）。
     *
     * <p>校验链：{@code app_auth_code} 非空（A04 一次有效 24h）→ 授权请求存在且未过期 →
     * 网关换取（复用 {@link AlipayAdapter#exchangeAppToken} 的组装/签名/验签，不另写一套）→
     * 成功后走 {@link #completeRequest} 同一套落库（令牌密文入库）；
     * 网关错误（如 {@code code=20001}）透传为失败，不伪造成功、不落 {@code VALID}。</p>
     */
    @Override
    @Transactional
    public void exchange(String tenantId, String authRequestNo, String appAuthCode) {
        if (isBlank(appAuthCode)) {
            throw new BizException(CommonErrorCode.PARAM_MISSING,
                    "app_auth_code 不能为空（A04：一次有效，24 小时）");
        }
        ChannelAuthRequestPO request = requestRepository.selectByRequestNo(tenantId, authRequestNo);
        if (request == null) {
            throw new BizException(CommonErrorCode.RESOURCE_NOT_FOUND, "授权请求不存在");
        }
        if (request.expireAt != null && request.expireAt.isBefore(LocalDateTime.now())) {
            request.status = "EXPIRED";
            requestRepository.updateById(request);
            throw new BizException(CommonErrorCode.PARAM_MISSING, "授权码已过期（24 小时）");
        }
        AlipayAdapter.AppTokenExchange result = exchangeClient().exchangeAppToken(appAuthCode);
        if (!result.ok()) {
            // 网关业务拒绝（20001 等）：未知/失败透传，登记流程保持 PENDING，不落 VALID
            throw new BizException(CommonErrorCode.PARAM_INVALID,
                    "支付宝换取失败 code=" + result.code()
                            + (result.subCode() == null ? "" : " sub_code=" + result.subCode()));
        }
        completeRequest(request.tenantId, authRequestNo, result.appAuthToken(),
                result.appRefreshToken(), result.authAppId(), result.reExpiresIn());
    }

    /**
     * 换取专用适配器：平台应用（直连，非 ISV 代调用）配置按需构建；
     * 换取是低频管理操作，不复用号源级适配器缓存。
     */
    private AlipayAdapter exchangeClient() {
        boolean certMode = "PUBLIC_CERT".equalsIgnoreCase(signMode);
        if (isBlank(gateway) || isBlank(privateKeyPem) || (certMode
                ? isBlank(alipayPublicCertPem)
                : isBlank(alipayPublicKeyPem))) {
            throw new BizException(CommonErrorCode.ADAPTER_NOT_READY,
                    "支付宝换取凭证未配置（pay.channel.alipay.gateway/private-key/"
                            + (certMode ? "alipay-public-cert" : "alipay-public-key")
                            + "），先用人工登记端点兜底");
        }
        if (certMode && (isBlank(appCertSn) || isBlank(rootCertSn))) {
            throw new BizException(CommonErrorCode.ADAPTER_NOT_READY,
                    "证书模式缺少 app_cert_sn/alipay_root_cert_sn（A05）");
        }
        AlipayAdapter.Config config = new AlipayAdapter.Config(exchangeMode, appId, privateKeyPem,
                alipayPublicKeyPem, gateway, Map.of(), null, signMode, appCertSn, rootCertSn,
                alipayPublicCertPem, false);
        return new AlipayAdapter(config);
    }

    @Override
    @Transactional
    public void refresh(String tenantId, String mchNo, String channelCode, String sourceNo,
                        String appAuthToken, String appRefreshToken, Long reExpiresInSeconds) {
        saveToken(tenantId, mchNo, sourceNo, appAuthToken, appRefreshToken, null,
                reExpiresInSeconds);
    }

    @Override
    @Transactional
    public void markRevoked(String tenantId, String mchNo, String channelCode, String sourceNo) {
        ChannelMerchantMappingPO mapping = findMapping(tenantId, mchNo, channelCode, sourceNo);
        mappingRepository.markTokenRevoked(mapping.id, tenantId);
    }

    @Override
    public void assertUsable(String tenantId, String mchNo, String channelCode, String sourceNo) {
        if (!ALIPAY.equalsIgnoreCase(channelCode)) {
            return;
        }
        ChannelMerchantMappingPO mapping = findMapping(tenantId, mchNo, channelCode, sourceNo);
        if (!VALID.equalsIgnoreCase(mapping.tokenStatus)
                || (mapping.tokenReExpiresAt != null
                        && !mapping.tokenReExpiresAt.isAfter(LocalDateTime.now()))) {
            throw new BizException(CommonErrorCode.MCH_CHANNEL_TOKEN_INVALID);
        }
    }

    @Override
    public TokenStatus status(String tenantId, String mchNo, String channelCode, String sourceNo) {
        ChannelMerchantMappingPO mapping = findMapping(tenantId, mchNo, channelCode, sourceNo);
        boolean usable = VALID.equalsIgnoreCase(mapping.tokenStatus)
                && (mapping.tokenReExpiresAt == null
                        || mapping.tokenReExpiresAt.isAfter(LocalDateTime.now()));
        return new TokenStatus(mapping.mchNo, mapping.sourceNo, mapping.tokenStatus,
                mapping.tokenReExpiresAt, usable);
    }

    private void saveToken(String tenantId, String mchNo, String sourceNo, String appAuthToken,
                           String appRefreshToken, String authAppId, Long reExpiresInSeconds) {
        if (isBlank(appAuthToken)) {
            throw new BizException(CommonErrorCode.PARAM_MISSING, "app_auth_token 不能为空");
        }
        ChannelMerchantMappingPO mapping = findMapping(tenantId, mchNo, ALIPAY, sourceNo);
        LocalDateTime now = LocalDateTime.now();
        LocalDateTime reExpires = reExpiresInSeconds == null ? null
                : now.plusSeconds(Math.max(0, reExpiresInSeconds));
        mappingRepository.updateToken(mapping.id, tenantId,
                secretCipher.encrypt(tenantId, appAuthToken),
                isBlank(appRefreshToken) ? null : secretCipher.encrypt(tenantId, appRefreshToken),
                VALID, now, now, reExpires);
        if (!isBlank(authAppId)) {
            mapping.authAppId = authAppId;
            mappingRepository.updateById(mapping);
        }
    }

    private ChannelMerchantMappingPO findMapping(String tenantId, String mchNo, String channelCode,
                                                 String sourceNo) {
        ChannelMerchantMappingPO mapping = mappingRepository.selectActive(tenantId, mchNo,
                ALIPAY, sourceNo);
        if (mapping == null) {
            throw new BizException(CommonErrorCode.RESOURCE_NOT_FOUND,
                    "该商户在此号源没有生效台账（先建档再授权）");
        }
        return mapping;
    }

    private static String encode(String value) {
        return value == null ? "" : URLEncoder.encode(value, StandardCharsets.UTF_8);
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }
}
