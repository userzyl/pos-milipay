package com.pay.milipay.channel.service.impl;

import com.pay.milipay.channel.repository.Query;
import com.pay.milipay.channel.repository.SourceCredentialRepository;
import com.pay.milipay.channel.repository.SourceRepository;
import com.pay.milipay.channel.repository.model.SourceCredentialPO;
import com.pay.milipay.channel.repository.model.SourcePO;
import com.pay.milipay.channel.service.SourceCredentialService;
import com.pay.milipay.common.error.BizException;
import com.pay.milipay.common.error.CommonErrorCode;
import com.pay.milipay.crypto.CertSnCalculator;
import com.pay.milipay.crypto.SecretCipher;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 号源级凭证实现（§4.12.2–§4.12.4）。
 *
 * <p>关键约束（改动前先读）：
 * <ol>
 *   <li><b>作用域是号源</b>：唯一键 = tenant_id + source_no + credential_version，禁止按渠道取凭证。</li>
 *   <li><b>信封加密</b>：所有敏感列走 {@link SecretCipher}，租户 ID 参与 AAD，跨租户解密必失败。</li>
 *   <li><b>只写不读</b>：对外只返回末 4 位与到期日；审计只记操作人/审批单号，不记明文。</li>
 *   <li><b>双版本并存</b>：轮换先落 PENDING，activate 才切 ACTIVE，旧版本 RETIRED 保留 180 天。</li>
 * </ol></p>
 */
@Service
@ConditionalOnProperty(prefix = "pay.channel", name = "enabled", havingValue = "true")
public class SourceCredentialServiceImpl implements SourceCredentialService {

    private static final org.slf4j.Logger log =
            org.slf4j.LoggerFactory.getLogger(SourceCredentialServiceImpl.class);

    private static final String STATUS_PENDING = "PENDING";
    private static final String STATUS_ACTIVE = "ACTIVE";
    private static final String STATUS_RETIRED = "RETIRED";
    private static final int SERIAL_TAIL_LENGTH = 4;
    /** F16：支付宝签名模式。 */
    private static final String PUBLIC_KEY = "PUBLIC_KEY";
    private static final String PUBLIC_CERT = "PUBLIC_CERT";
    private static final String WX_PUB_KEY = "PUB_KEY";

    private final SourceCredentialRepository repository;
    private final SourceRepository sourceRepository;
    private final SecretCipher secretCipher;
    /** S12：适配器缓存失效（pay-trade 实现）；未装配仅告警，不阻断凭证落库。 */
    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private org.springframework.beans.factory.ObjectProvider<
            com.pay.milipay.contracts.channel.ChannelAdapterCacheApi> adapterCacheApiProvider;

    /** S13：能力矩阵含 WXPAY/MICROPAY 时必须录入 V2 凭证；未装配时跳过能力检查。 */
    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private org.springframework.beans.factory.ObjectProvider<
            com.pay.milipay.channel.service.ChannelQueryService> channelQueryServiceProvider;
    /** 当前运行环境（PROD/SANDBOX），凭证按环境隔离（M06）。 */
    private final String env;

    public SourceCredentialServiceImpl(SourceCredentialRepository repository,
                                       SourceRepository sourceRepository,
                                       SecretCipher secretCipher,
                                       @org.springframework.beans.factory.annotation.Value(
                                               "${pay.channel.env:PROD}") String env) {
        this.repository = repository;
        this.sourceRepository = sourceRepository;
        this.secretCipher = secretCipher;
        this.env = env == null ? "PROD" : env.trim().toUpperCase();
    }

    @Override
    public Optional<CredentialSnapshot> activeCredential(String tenantId, String sourceNo) {
        if (isBlank(tenantId) || isBlank(sourceNo)) {
            return Optional.empty();
        }
        SourceCredentialPO po = repository.selectActiveEnv(tenantId, sourceNo, env);
        return po == null ? Optional.empty() : Optional.of(decrypt(po));
    }

    @Override
    public Optional<CredentialSnapshot> credentialByVersion(String tenantId, String sourceNo,
                                                            String credentialVersion) {
        if (isBlank(tenantId) || isBlank(sourceNo) || isBlank(credentialVersion)) {
            return Optional.empty();
        }
        SourceCredentialPO po = repository.selectByVersion(tenantId, sourceNo, credentialVersion);
        return po == null ? Optional.empty() : Optional.of(decrypt(po));
    }

    @Override
    @Transactional
    public CredentialView rotate(RotateCommand command) {
        validate(command);
        if (!sourceOwnedBy(command.tenantId(), command.sourceNo())) {
            // 凭证挂到不属于自己的号源 = 跨服务商串号（§4.12.5 第 6 问）
            throw new BizException(CommonErrorCode.RESOURCE_NOT_FOUND, "号源不存在或不属于该租户");
        }
        String nextVersion = nextVersion(command.tenantId(), command.sourceNo());
        // F16 / 09 §4.11 ③：轮换预检——写库前先验证新凭证"可解密"（格式合法性已由
        // validate() 覆盖：证书 PEM 可解析、SN 与证书一致、V2 密钥 32 字节等）。
        // 若加密配置异常（密钥轮换未同步等），落库后才发现会导致 ACTIVE 版本不可用，
        // 所以对每个非空敏感字段做加密→回读比对，不一致直接拒绝轮换。
        precheckDecryptable(command.tenantId(), command);
        SourceCredentialPO po = new SourceCredentialPO();
        LocalDateTime now = LocalDateTime.now();
        po.version = 0;
        po.createdAt = now;
        po.updatedAt = now;
        po.createdBy = blankToDefault(command.approvedBy(), "system");
        po.tenantId = command.tenantId();
        po.sourceNo = command.sourceNo();
        po.channelCode = command.channelCode().trim().toUpperCase(Locale.ROOT);
        po.credentialVersion = nextVersion;
        po.status = STATUS_PENDING;
        po.partnerMode = Boolean.TRUE.equals(command.partnerMode()) ? 1 : 0;
        // M06：凭证带环境标记；未显式指定时按 PROD（fail-closed，非生产必须显式录入环境）。
        po.env = isBlank(command.env()) ? "PROD" : command.env().trim().toUpperCase();
        po.spMchIdCipher = encryptIfPresent(command.tenantId(), command.spMchId());
        po.subMchIdCipher = encryptIfPresent(command.tenantId(), command.subMchId());
        po.spAppIdCipher = encryptIfPresent(command.tenantId(), command.spAppId());
        po.subAppIdCipher = encryptIfPresent(command.tenantId(), command.subAppId());
        po.appIdCipher = encryptIfPresent(command.tenantId(), command.appId());
        po.appAuthTokenCipher = encryptIfPresent(command.tenantId(), command.appAuthToken());
        po.apiV3KeyCipher = encryptIfPresent(command.tenantId(), command.apiV3Key());
        po.privateKeyCipher = encryptIfPresent(command.tenantId(), command.privateKeyPem());
        po.publicKeyCipher = encryptIfPresent(command.tenantId(), command.publicKeyPem());
        po.appCertSnCipher = encryptIfPresent(command.tenantId(), command.appCertSn());
        po.rootCertSnCipher = encryptIfPresent(command.tenantId(), command.rootCertSn());
        po.appCertSnCipher = encryptIfPresent(command.tenantId(), command.appCertSn());
        po.rootCertSnCipher = encryptIfPresent(command.tenantId(), command.rootCertSn());
        po.serialNoTail = lastFourOf(command.serialNo());
        // M03：完整序列号密文 + 微信支付公钥 ID/签名模式；存量只有末 4 位的需重录
        po.serialNoCipher = encryptIfPresent(command.tenantId(), command.serialNo());
        po.wxPublicKeyId = command.wxPublicKeyId();
        po.signMode = normalizeSignMode(po.channelCode, command.signMode());
        // F16：支付宝证书模式三张证书；SN 一律以证书计算值为准，不采用请求体（防止手填漂移）
        po.appPublicCertCipher = encryptIfPresent(command.tenantId(), command.appPublicCertPem());
        po.alipayPublicCertCipher =
                encryptIfPresent(command.tenantId(), command.alipayPublicCertPem());
        po.alipayRootCertCipher =
                encryptIfPresent(command.tenantId(), command.alipayRootCertPem());
        // S13：微信 APIv2 密钥（32 字节）与商户 API 证书 PEM；撤销双向 TLS 用
        po.v2ApiKeyCipher = encryptIfPresent(command.tenantId(), command.v2ApiKey());
        po.clientCertPemCipher = encryptIfPresent(command.tenantId(), command.clientCertPem());
        if ("ALIPAY".equals(po.channelCode) && PUBLIC_CERT.equals(po.signMode)) {
            po.appCertSnCipher = encryptIfPresent(command.tenantId(),
                    CertSnCalculator.certSn(command.appPublicCertPem()));
            po.rootCertSnCipher = encryptIfPresent(command.tenantId(),
                    CertSnCalculator.rootCertSn(command.alipayRootCertPem()));
        }
        po.expireAt = command.expireAt();
        po.effectiveFrom = command.effectiveFrom() == null ? now : command.effectiveFrom();
        po.approvedBy = command.approvedBy();
        po.opNo = command.opNo();
        po.remark = command.remark();
        repository.insert(po);
        evict(command.tenantId(), command.sourceNo(), po.credentialVersion);
        return toView(po);
    }

    @Override
    @Transactional
    public CredentialView activate(String tenantId, String sourceNo, String credentialVersion) {
        if (isBlank(tenantId) || isBlank(sourceNo) || isBlank(credentialVersion)) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        SourceCredentialPO target = repository.selectByVersion(tenantId, sourceNo, credentialVersion);
        if (target == null) {
            throw new BizException(CommonErrorCode.RESOURCE_NOT_FOUND);
        }
        LocalDateTime now = LocalDateTime.now();
        LocalDateTime effectiveFrom = target.effectiveFrom == null ? now : target.effectiveFrom;
        // S01：写路径带 version 条件更新（乐观锁），并发切流直接拒绝，避免双 ACTIVE。
        int currentVersion = target.version == null ? 0 : target.version;
        int updated = repository.update(null, new com.pay.milipay.channel.repository.Update<SourceCredentialPO>()
                .eq("id", target.id)
                .eq("version", currentVersion)
                .set("status", STATUS_ACTIVE)
                .set("effective_from", effectiveFrom)
                .set("version", currentVersion + 1));
        if (updated == 0) {
            log.warn("op=SOURCE_CREDENTIAL_ACTIVATE result=CONFLICT tenant={} source={} version={}",
                    tenantId, sourceNo, credentialVersion);
            throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION,
                    "凭证状态已被并发修改，请刷新后重试");
        }
        target.status = STATUS_ACTIVE;
        target.effectiveFrom = effectiveFrom;
        target.version = currentVersion + 1;
        repository.retireOthers(tenantId, sourceNo, credentialVersion, now);
        evict(tenantId, sourceNo, credentialVersion);
        // S01 过渡留痕：op_log 接线归 S09 批次，本簇先用结构化 warn 打点。
        log.warn("op=SOURCE_CREDENTIAL_ACTIVATE tenant={} source={} credential_version={} "
                        + "approved_by={} op_no={}",
                tenantId, sourceNo, credentialVersion, target.approvedBy, target.opNo);
        return toView(target);
    }

    @Override
    public List<CredentialView> listBySource(String tenantId, String sourceNo) {
        return repository.selectBySource(tenantId, sourceNo).stream().map(this::toView).toList();
    }

    @Override
    public void evict(String tenantId, String sourceNo, String credentialVersion) {
        // 进程内缓存由适配器工厂持有；本服务只负责声明"该失效"。
        // 多实例部署下的跨节点失效列入待确认（当前单实例单体，见评审报告）。
        com.pay.milipay.contracts.channel.ChannelAdapterCacheApi api = adapterCacheApiProvider == null
                ? null : adapterCacheApiProvider.getIfAvailable();
        if (api == null) {
            log.warn("op=ADAPTER_CACHE_INVALIDATE result=SKIP reason=cache-api-not-wired tenant={} source={}",
                    tenantId, sourceNo);
            return;
        }
        try {
            api.invalidateAll();
            log.warn("op=ADAPTER_CACHE_INVALIDATE tenant={} source={} version={}",
                    tenantId, sourceNo, credentialVersion);
        } catch (RuntimeException e) {
            log.warn("op=ADAPTER_CACHE_INVALIDATE result=FAIL reason={}", e.getMessage());
        }
    }

    @Override
    public void validate(RotateCommand command) {
        if (command == null || isBlank(command.tenantId()) || isBlank(command.sourceNo())
                || isBlank(command.channelCode())) {
            throw new BizException(CommonErrorCode.PARAM_MISSING, "租户、号源、渠道不能为空");
        }
        String channel = command.channelCode().trim().toUpperCase(Locale.ROOT);
        boolean partner = Boolean.TRUE.equals(command.partnerMode());
        switch (channel) {
            case "WXPAY" -> {
                if (partner && (isBlank(command.spMchId()) || isBlank(command.subMchId())
                        || isBlank(command.spAppId()))) {
                    throw new BizException(CommonErrorCode.PARAM_MISSING,
                            "微信服务商模式必填 sp_mchid / sub_mchid / sp_appid");
                }
                // F14③：子商户号不能等于服务商号（防止把服务商自己的号当子商户上送）
                if (partner && !isBlank(command.subMchId())
                        && command.subMchId().equals(command.spMchId())) {
                    throw new BizException(CommonErrorCode.PARAM_MISSING,
                            "子商户号不能等于服务商商户号");
                }
                if (isBlank(command.privateKeyPem()) || isBlank(command.apiV3Key())) {
                    throw new BizException(CommonErrorCode.PARAM_MISSING,
                            "微信必填商户私钥与 APIv3 密钥");
                }
                // M03：服务商模式签名头必须用完整商户 API 证书序列号，不能只填末 4 位
                if (partner && isBlank(command.serialNo())) {
                    throw new BizException(CommonErrorCode.PARAM_MISSING,
                            "服务商模式必填完整商户API证书序列号");
                }
                String wxSignMode = normalizeSignMode(channel, command.signMode());
                if (!WX_PUB_KEY.equals(wxSignMode) && !"CERT".equals(wxSignMode)) {
                    throw new BizException(CommonErrorCode.PARAM_MISSING,
                            "微信签名模式只能是 PUB_KEY 或 CERT");
                }
                // S13：V2 付款码凭证。两项成对出现；APIv2 密钥固定 32 字节（V204）
                boolean anyV2 = !isBlank(command.v2ApiKey())
                        || !isBlank(command.clientCertPem());
                boolean micropaySupported = channelQueryServiceProvider != null
                        && channelQueryServiceProvider.getIfAvailable() != null
                        && channelQueryServiceProvider.getIfAvailable()
                        .capabilities("WXPAY").contains("MICROPAY");
                if (micropaySupported && (isBlank(command.v2ApiKey())
                        || isBlank(command.clientCertPem()))) {
                    throw new BizException(CommonErrorCode.PARAM_MISSING,
                            "号源声明支持微信付款码，必填 APIv2 密钥与商户 API 证书");
                }
                if (anyV2 && (isBlank(command.v2ApiKey())
                        || isBlank(command.clientCertPem()))) {
                    throw new BizException(CommonErrorCode.PARAM_MISSING,
                            "微信 V2 付款码凭证必须同时提供 APIv2 密钥与商户 API 证书");
                }
                if (!isBlank(command.v2ApiKey())
                        && command.v2ApiKey().getBytes(java.nio.charset.StandardCharsets.UTF_8)
                        .length != 32) {
                    throw new BizException(CommonErrorCode.PARAM_MISSING,
                            "微信 APIv2 密钥必须是 32 字节");
                }
                if (!isBlank(command.clientCertPem())) {
                    requireCertificatePem(command.clientCertPem(), "商户 API 证书");
                    // S13：证书序列号必须与录入的完整 serial_no 一致，防止录错证书。
                    if (!isBlank(command.serialNo())) {
                        String certSn = com.pay.milipay.crypto.CertSnCalculator
                                .certSn(command.clientCertPem());
                        if (!certSn.equalsIgnoreCase(command.serialNo().trim())) {
                            throw new BizException(CommonErrorCode.PARAM_INVALID,
                                    "商户 API 证书与证书序列号不一致");
                        }
                    }
                }
            }
            case "ALIPAY" -> {
                if (isBlank(command.appId()) || isBlank(command.privateKeyPem())) {
                    throw new BizException(CommonErrorCode.PARAM_MISSING,
                            "支付宝必填 app_id 与应用私钥");
                }
                if (partner && isBlank(command.appAuthToken())) {
                    throw new BizException(CommonErrorCode.PARAM_MISSING,
                            "支付宝 ISV 模式必填 app_auth_token");
                }
                // F16：证书模式必须三张证书齐全，且 SN 与证书一致（A08/A09）
                String signMode = normalizeSignMode(channel, command.signMode());
                if (!PUBLIC_KEY.equals(signMode) && !PUBLIC_CERT.equals(signMode)) {
                    throw new BizException(CommonErrorCode.PARAM_MISSING,
                            "支付宝签名模式只能是 PUBLIC_KEY 或 PUBLIC_CERT");
                }
                if (PUBLIC_CERT.equals(signMode)) {
                    if (isBlank(command.appPublicCertPem())
                            || isBlank(command.alipayPublicCertPem())
                            || isBlank(command.alipayRootCertPem())) {
                        throw new BizException(CommonErrorCode.PARAM_MISSING,
                                "证书模式必填应用公钥证书/支付宝公钥证书/支付宝根证书");
                    }
                    String appCertSn = CertSnCalculator.certSn(command.appPublicCertPem());
                    if (!isBlank(command.appCertSn())
                            && !appCertSn.equals(command.appCertSn().trim())) {
                        throw new BizException(CommonErrorCode.PARAM_MISSING,
                                "app_cert_sn 与上传的应用公钥证书不一致");
                    }
                    String rootCertSn = CertSnCalculator.rootCertSn(command.alipayRootCertPem());
                    if (!isBlank(command.rootCertSn())
                            && !rootCertSn.equals(command.rootCertSn().trim())) {
                        throw new BizException(CommonErrorCode.PARAM_MISSING,
                                "alipay_root_cert_sn 与上传的根证书不一致");
                    }
                }
            }
            default -> {
                // 银联/数币骨架期：允许入库但能力位为空集，路由不会选中
            }
        }
        if (command.expireAt() != null && command.expireAt().isBefore(LocalDateTime.now())) {
            throw new BizException(CommonErrorCode.PARAM_MISSING, "凭证到期日不能早于当前时刻");
        }
    }

    /**
     * F16：轮换预检——所有非空敏感字段加密后必须能回读还原，否则视为加密配置
     * 异常（如主密钥未同步），拒绝落库。此检查与渠道无关，对全渠道生效。
     */
    private void precheckDecryptable(String tenantId, RotateCommand command) {
        // Arrays.asList 允许 null（未填字段跳过）；List.of 遇 null 直接 NPE。
        List<String> fields = java.util.Arrays.asList(
                command.spMchId(), command.subMchId(), command.spAppId(), command.subAppId(),
                command.appId(), command.appAuthToken(), command.apiV3Key(),
                command.privateKeyPem(), command.publicKeyPem(), command.appCertSn(),
                command.rootCertSn(), command.serialNo(), command.appPublicCertPem(),
                command.alipayPublicCertPem(), command.alipayRootCertPem(),
                command.v2ApiKey(), command.clientCertPem());
        for (String value : fields) {
            if (isBlank(value)) {
                continue;
            }
            String cipher;
            String back;
            try {
                cipher = secretCipher.encrypt(tenantId, value);
                back = isBlank(cipher) ? null : secretCipher.decrypt(tenantId, cipher);
            } catch (RuntimeException e) {
                throw new BizException(CommonErrorCode.PARAM_INVALID,
                        "轮换预检未通过：新凭证加解密失败（请检查信封加密配置）");
            }
            if (!value.equals(back)) {
                throw new BizException(CommonErrorCode.PARAM_INVALID,
                        "轮换预检未通过：新凭证加密回读不一致（请检查信封加密配置）");
            }
        }
    }

    @Override
    public boolean sourceOwnedBy(String tenantId, String sourceNo) {
        if (isBlank(tenantId) || isBlank(sourceNo)) {
            return false;
        }
        SourcePO source = sourceRepository.selectOne(new Query<SourcePO>().eq("source_no", sourceNo));
        return source != null && tenantId.equals(source.ownerTenantId);
    }

    @Override
    public List<CredentialView> expiringWithin(String tenantId, int days) {
        if (days <= 0) {
            return List.of();
        }
        LocalDateTime now = LocalDateTime.now();
        LocalDateTime until = now.plusDays(days);
        List<CredentialView> result = new ArrayList<>();
        for (SourceCredentialPO po : repository.selectList(new Query<SourceCredentialPO>()
                .eq("tenant_id", tenantId)
                .isNotNull("expire_at")
                .between("expire_at", now, until))) {
            result.add(toView(po));
        }
        return result;
    }

    /** 版本号自增：VC + 4 位序号，取该号源现有最大序号 +1。 */
    private String nextVersion(String tenantId, String sourceNo) {
        int max = 0;
        for (SourceCredentialPO po : repository.selectBySource(tenantId, sourceNo)) {
            String version = po.credentialVersion;
            if (version != null && version.length() > 2) {
                try {
                    max = Math.max(max, Integer.parseInt(version.substring(2)));
                } catch (NumberFormatException ignore) {
                    // 非标准版本号不参与自增
                }
            }
        }
        return String.format("VC%04d", max + 1);
    }

    private CredentialSnapshot decrypt(SourceCredentialPO po) {
        String tenantId = po.tenantId;
        String serialNo = decryptIfPresent(tenantId, po.serialNoCipher);
        if (isBlank(serialNo)) {
            // M03：存量只有末 4 位，签名头必须用完整序列号；上线检查时重录
            serialNo = po.serialNoTail;
            log.warn("serial_no 使用末4位回落 tenant={} source={}（需重录完整序列号）",
                    tenantId, po.sourceNo);
        }
        return new CredentialSnapshot(po.tenantId, po.sourceNo, po.channelCode,
                po.credentialVersion, po.partnerMode != null && po.partnerMode == 1,
                decryptIfPresent(tenantId, po.spMchIdCipher),
                decryptIfPresent(tenantId, po.subMchIdCipher),
                decryptIfPresent(tenantId, po.spAppIdCipher),
                decryptIfPresent(tenantId, po.subAppIdCipher),
                decryptIfPresent(tenantId, po.appIdCipher),
                decryptIfPresent(tenantId, po.appAuthTokenCipher),
                decryptIfPresent(tenantId, po.apiV3KeyCipher),
                decryptIfPresent(tenantId, po.privateKeyCipher),
                decryptIfPresent(tenantId, po.publicKeyCipher),
                decryptIfPresent(tenantId, po.appCertSnCipher),
                decryptIfPresent(tenantId, po.rootCertSnCipher),
                serialNo, po.expireAt, po.env, po.wxPublicKeyId, po.signMode,
                decryptIfPresent(tenantId, po.appPublicCertCipher),
                decryptIfPresent(tenantId, po.alipayPublicCertCipher),
                decryptIfPresent(tenantId, po.alipayRootCertCipher),
                decryptIfPresent(tenantId, po.v2ApiKeyCipher),
                decryptIfPresent(tenantId, po.clientCertPemCipher));
    }

    private CredentialView toView(SourceCredentialPO po) {
        return new CredentialView(po.sourceNo, po.channelCode, po.credentialVersion, po.status,
                po.partnerMode != null && po.partnerMode == 1, po.serialNoTail, po.expireAt,
                po.effectiveFrom, po.retiredAt, po.approvedBy, po.opNo);
    }

    private String encryptIfPresent(String tenantId, String plaintext) {
        return isBlank(plaintext) ? null : secretCipher.encrypt(tenantId, plaintext);
    }

    /**
     * F16：签名模式归一化。未填时按渠道取默认（微信 PUB_KEY、支付宝 PUBLIC_KEY），
     * 保证存量无该字段的凭证语义不变。
     */
    private static String normalizeSignMode(String channelCode, String signMode) {
        if (!isBlank(signMode)) {
            return signMode.trim().toUpperCase(Locale.ROOT);
        }
        return "WXPAY".equals(channelCode) ? WX_PUB_KEY : PUBLIC_KEY;
    }

    private String decryptIfPresent(String tenantId, String ciphertext) {
        return isBlank(ciphertext) ? null : secretCipher.decrypt(tenantId, ciphertext);
    }

    /** S13：证书 PEM 必须能被 JDK 解析，避免把私钥或错误文件当证书录入。 */
    private static void requireCertificatePem(String pem, String fieldName) {
        try {
            java.security.cert.CertificateFactory factory =
                    java.security.cert.CertificateFactory.getInstance("X.509");
            factory.generateCertificate(new java.io.ByteArrayInputStream(
                    pem.getBytes(java.nio.charset.StandardCharsets.UTF_8)));
        } catch (Exception e) {
            throw new BizException(CommonErrorCode.PARAM_MISSING, fieldName + " 不是合法的 X.509 证书 PEM");
        }
    }

    private static String lastFourOf(String value) {
        if (isBlank(value)) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.length() <= SERIAL_TAIL_LENGTH
                ? trimmed : trimmed.substring(trimmed.length() - SERIAL_TAIL_LENGTH);
    }

    private static String blankToDefault(String value, String fallback) {
        return isBlank(value) ? fallback : value;
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }
}
