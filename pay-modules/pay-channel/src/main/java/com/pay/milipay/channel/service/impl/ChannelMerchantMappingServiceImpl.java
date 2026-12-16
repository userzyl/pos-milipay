package com.pay.milipay.channel.service.impl;

import com.pay.milipay.channel.repository.ChannelMerchantMappingRepository;
import com.pay.milipay.channel.repository.SourceRepository;
import com.pay.milipay.channel.repository.model.ChannelMerchantMappingPO;
import com.pay.milipay.channel.repository.model.SourcePO;
import com.pay.milipay.channel.service.ChannelMerchantMappingService;
import com.pay.milipay.common.error.BizException;
import com.pay.milipay.common.error.CommonErrorCode;
import com.pay.milipay.contracts.channel.ChannelMerchantMappingApi;
import com.pay.milipay.crypto.SecretCipher;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * P-D1：商户 × 渠道 × 号源映射台账实现。
 *
 * <p>关键约束：
 * <ol>
 *   <li>同一渠道下同一子商户号只能归属一个商户（{@code uk_2} + 盲索引），防"大商户模式"；</li>
 *   <li>不提供原地修改 {@code channel_merchant_id} 的方法，换绑只能旧行失效 + 新行；</li>
 *   <li>渠道商户号与令牌信封加密（租户 ID 参与 AAD），跨租户解密必失败。</li>
 * </ol></p>
 */
@Service
@ConditionalOnProperty(prefix = "pay.channel", name = "enabled", havingValue = "true")
public class ChannelMerchantMappingServiceImpl
        implements ChannelMerchantMappingService, ChannelMerchantMappingApi {

    private static final org.slf4j.Logger log =
            org.slf4j.LoggerFactory.getLogger(ChannelMerchantMappingServiceImpl.class);

    private static final String ACTIVE = "ACTIVE";
    private static final String EXPIRED = "EXPIRED";
    private static final String REVOKED = "REVOKED";

    private final ChannelMerchantMappingRepository repository;
    private final SourceRepository sourceRepository;
    private final SecretCipher secretCipher;
    private final String hashKey;

    /** P-D1：迁移时读取存量凭证（同模块服务）与商户分配（pay-route 契约）。 */
    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private com.pay.milipay.channel.service.SourceCredentialService sourceCredentialService;

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private com.pay.milipay.contracts.route.SourceAllocationQueryApi sourceAllocationQueryApi;

    /** P-D1：迁移执行需双人确认（M07/F01 同一套）。 */
    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private com.pay.milipay.contracts.govern.DualConfirmationApi dualConfirmationApi;

    public ChannelMerchantMappingServiceImpl(
            ChannelMerchantMappingRepository repository,
            SourceRepository sourceRepository,
            SecretCipher secretCipher,
            @Value("${pay.channel.mapping-hash-key:milipay-local-dev}") String hashKey) {
        this.repository = repository;
        this.sourceRepository = sourceRepository;
        this.secretCipher = secretCipher;
        this.hashKey = hashKey == null || hashKey.isBlank() ? "milipay-local-dev" : hashKey;
    }

    @Override
    @Transactional
    public ChannelMerchantMappingApi.MappingSnapshot register(RegisterCommand command) {
        validate(command);
        String channel = command.channelCode().trim().toUpperCase(Locale.ROOT);
        String hash = blindIndex(channel, command.channelMerchantId());
        ChannelMerchantMappingPO sameId = repository.selectByHash(channel, hash);
        if (sameId != null && !(command.tenantId().equals(sameId.tenantId)
                && command.mchNo().equals(sameId.mchNo))) {
            throw new BizException(CommonErrorCode.PARAM_MISSING,
                    "子商户号已被占用：商户 " + sameId.mchNo + "，渠道 " + channel
                            + "，服务商 " + sameId.spNo + "，号源 " + sameId.sourceNo
                            + "，子商户号后4位 "
                            + lastFourChars(decryptIfPresent(sameId.tenantId, sameId.channelMerchantIdCipher)));
        }
        ChannelMerchantMappingPO existing = repository.selectActive(command.tenantId(),
                command.mchNo(), channel, command.sourceNo());
        if (existing != null) {
            throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION,
                    "该商户在此号源已有生效映射，请先失效旧行再建档");
        }
        ensureSourceOwner(command, channel);
        // P-D1 / F14③：间连模式下子商户号不得等于服务商商户号（红线 10）；
        // 直连（sp_no=0）的台账商户号就是自有商户号，按设计允许相等。
        boolean directMapping = command.spNo() == null || command.spNo().isBlank()
                || "0".equals(command.spNo());
        if (!directMapping && sourceCredentialService != null) {
            var credential = sourceCredentialService.activeCredential(
                    command.tenantId(), command.sourceNo()).orElse(null);
            if (credential != null && credential.partnerMode()
                    && command.channelMerchantId().equals(credential.spMchId())) {
                throw new BizException(CommonErrorCode.PARAM_INVALID,
                        "子商户号不能等于服务商商户号（红线 10）");
            }
        }
        ChannelMerchantMappingPO po = new ChannelMerchantMappingPO();
        LocalDateTime now = LocalDateTime.now();
        po.version = 0;
        po.createdAt = now;
        po.updatedAt = now;
        po.createdBy = operator(command.operator());
        po.tenantId = command.tenantId();
        po.mchNo = command.mchNo();
        po.spNo = command.spNo() == null || command.spNo().isBlank() ? "0" : command.spNo();
        po.channelCode = channel;
        po.sourceNo = command.sourceNo();
        po.channelMerchantIdCipher = secretCipher.encrypt(command.tenantId(),
                command.channelMerchantId());
        po.channelMerchantIdHash = hash;
        po.subAppid = blankToNull(command.subAppid());
        po.authAppId = blankToNull(command.authAppId());
        po.reportStatus = command.reportStatus() == null || command.reportStatus().isBlank()
                ? "UNSUBMITTED" : command.reportStatus().trim().toUpperCase(Locale.ROOT);
        po.scenesJson = toScenesJson(command.scenes());
        po.appAuthTokenCipher = encryptIfPresent(command.tenantId(), command.appAuthToken());
        po.tokenStatus = command.appAuthToken() == null || command.appAuthToken().isBlank()
                ? null : "VALID";
        po.tokenIssuedAt = po.tokenStatus == null ? null : now;
        po.tokenReExpiresAt = command.tokenReExpiresAt();
        po.effectiveFrom = now;
        po.status = ACTIVE;
        repository.insert(po);
        return toSnapshot(po);
    }

    @Override
    @Transactional
    public ChannelMerchantMappingApi.MappingSnapshot markStatus(String tenantId, Long id,
                                                                String status) {
        String normalized = status == null ? "" : status.trim().toUpperCase(Locale.ROOT);
        if (!EXPIRED.equals(normalized) && !REVOKED.equals(normalized)) {
            throw new BizException(CommonErrorCode.PARAM_MISSING, "状态只能置为 EXPIRED 或 REVOKED");
        }
        ChannelMerchantMappingPO po = require(tenantId, id);
        if (!ACTIVE.equals(po.status)) {
            throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION,
                    "当前台账非 ACTIVE，不能再次变更: " + po.status);
        }
        LocalDateTime now = LocalDateTime.now();
        repository.updateStatus(id, tenantId, normalized, now);
        po.status = normalized;
        po.expireAt = now;
        return toSnapshot(po);
    }

    @Override
    @Transactional
    public ChannelMerchantMappingApi.MappingSnapshot expire(String tenantId, Long id) {
        return markStatus(tenantId, id, EXPIRED);
    }

    @Override
    @Transactional
    public ChannelMerchantMappingApi.MappingSnapshot saveToken(String tenantId, Long id,
                                                                String appAuthToken,
                                                                String appRefreshToken,
                                                                LocalDateTime reExpiresAt,
                                                                String operator) {
        ChannelMerchantMappingPO po = require(tenantId, id);
        if (appAuthToken == null || appAuthToken.isBlank()) {
            throw new BizException(CommonErrorCode.PARAM_MISSING, "app_auth_token 不能为空");
        }
        LocalDateTime now = LocalDateTime.now();
        repository.updateToken(id, tenantId,
                secretCipher.encrypt(tenantId, appAuthToken),
                encryptIfPresent(tenantId, appRefreshToken), "VALID", now, now, reExpiresAt);
        po.appAuthTokenCipher = secretCipher.encrypt(tenantId, appAuthToken);
        po.tokenStatus = "VALID";
        po.tokenIssuedAt = now;
        po.tokenRefreshedAt = now;
        po.tokenReExpiresAt = reExpiresAt;
        return toSnapshot(po);
    }

    @Override
    public List<ChannelMerchantMappingApi.MappingSnapshot> listByMerchant(String tenantId,
                                                                          String mchNo) {
        return repository.selectByMerchant(tenantId, mchNo).stream().map(this::toSnapshot).toList();
    }

    @Override
    public List<ChannelMerchantMappingApi.MappingSnapshot> listBySource(String sourceNo) {
        return repository.selectBySource(sourceNo).stream().map(this::toSnapshot).toList();
    }

    @Override
    public List<ChannelMerchantMappingApi.MappingSnapshot> listBySp(String spNo) {
        return repository.selectBySp(spNo).stream().map(this::toSnapshot).toList();
    }

    @Override
    public java.util.Optional<ChannelMerchantMappingApi.MappingSnapshot> findActive(
            String tenantId, String mchNo, String channelCode, String sourceNo) {
        if (isBlank(tenantId) || isBlank(mchNo) || isBlank(channelCode) || isBlank(sourceNo)) {
            return java.util.Optional.empty();
        }
        ChannelMerchantMappingPO po = repository.selectActive(tenantId, mchNo,
                channelCode.trim().toUpperCase(Locale.ROOT), sourceNo);
        return po == null ? java.util.Optional.empty() : java.util.Optional.of(toSnapshot(po));
    }

    @Override
    public boolean hasActiveMapping(String tenantId, String mchNo, String channelCode) {
        if (isBlank(tenantId) || isBlank(mchNo) || isBlank(channelCode)) {
            return false;
        }
        return repository.countActiveByChannel(tenantId, mchNo,
                channelCode.trim().toUpperCase(Locale.ROOT)) > 0;
    }

    /**
     * P1-7：台账"为准"口径需要读任意状态行（FROZEN/REVOKED 等非 ACTIVE 行不进 findActive）。
     * 复用 selectByMerchant（按 id 倒序，含全部状态），渠道级/号源级在内存过滤取最新一条。
     */
    @Override
    public java.util.Optional<ChannelMerchantMappingApi.MappingSnapshot> findLatestMapping(
            String tenantId, String mchNo, String channelCode, String sourceNo) {
        if (isBlank(tenantId) || isBlank(mchNo) || isBlank(channelCode)) {
            return java.util.Optional.empty();
        }
        String channel = channelCode.trim().toUpperCase(Locale.ROOT);
        return repository.selectByMerchant(tenantId, mchNo).stream()
                .filter(po -> channel.equals(po.channelCode))
                .filter(po -> sourceNo == null || sourceNo.isBlank()
                        || sourceNo.equals(po.sourceNo))
                .findFirst()
                .map(this::toSnapshot);
    }

    @Override
    public boolean sceneOpen(String tenantId, String mchNo, String channelCode, String sourceNo,
                             String scene) {
        if (scene == null || scene.isBlank()) {
            return false;
        }
        return findActive(tenantId, mchNo, channelCode, sourceNo)
                .map(mapping -> mapping.scenes().contains(scene.trim().toUpperCase(Locale.ROOT)))
                .orElse(false);
    }

    @Override
    public boolean hasUsableToken(String tenantId, String mchNo, String channelCode,
                                  String sourceNo) {
        ChannelMerchantMappingApi.MappingSnapshot mapping =
                findActive(tenantId, mchNo, channelCode, sourceNo).orElse(null);
        if (mapping == null) {
            return false;
        }
        if (!"ALIPAY".equalsIgnoreCase(channelCode)) {
            return true;
        }
        if (!"VALID".equalsIgnoreCase(mapping.tokenStatus())) {
            return false;
        }
        return mapping.tokenReExpiresAt() == null
                || mapping.tokenReExpiresAt().isAfter(LocalDateTime.now());
    }

    @Override
    public java.util.Optional<ChannelMerchantMappingApi.MappingSnapshot> findByChannelMerchantId(
            String channelCode, String channelMerchantId) {        if (isBlank(channelCode) || isBlank(channelMerchantId)) {
            return java.util.Optional.empty();
        }
        String channel = channelCode.trim().toUpperCase(Locale.ROOT);
        ChannelMerchantMappingPO po = repository.selectByHash(channel,
                blindIndex(channel, channelMerchantId));
        return po == null ? java.util.Optional.empty() : java.util.Optional.of(toSnapshot(po));
    }

    /** P-D3 → P-D1：进件完成后建台账；已存在则幂等跳过。 */
    @Override
    @Transactional
    public void registerFromApplyment(String tenantId, String mchNo, String spNo,
                                      String channelCode, String sourceNo,
                                      String channelMerchantId, String subAppid,
                                      String applymentId, String businessCode,
                                      Set<String> scenes) {
        if (repository.selectActive(tenantId, mchNo, channelCode, sourceNo) != null) {
            return;
        }
        register(new RegisterCommand(tenantId, mchNo, spNo, channelCode, sourceNo,
                channelMerchantId, subAppid, null, "ACTIVE", scenes, null, null, "applyment"));
    }

    /** P-D1：存量凭证 → 台账迁移预览；只读，不落库。 */
    @Override
    public List<MigrationDraft> previewFromCredential(String spNo) {
        if (isBlank(spNo) || "0".equals(spNo)) {
            throw new BizException(CommonErrorCode.PARAM_MISSING, "仅服务商号源支持存量迁移");
        }
        if (sourceCredentialService == null || sourceAllocationQueryApi == null) {
            throw new BizException(CommonErrorCode.DEPENDENCY_UNAVAILABLE,
                    "凭证或分配查询未装配，无法生成迁移预览");
        }
        List<MigrationDraft> drafts = new java.util.ArrayList<>();
        for (SourcePO source : sourceRepository.selectByOwnerTenant(spNo)) {
            var credential = sourceCredentialService.activeCredential(spNo, source.sourceNo)
                    .orElse(null);
            Set<String> scenes = new LinkedHashSet<>(sourceRepository.selectOpenScenes(source.sourceNo));
            for (var allocation : sourceAllocationQueryApi.activeBySource(source.sourceNo)) {
                String mchNo = allocation.mchNo();
                if (isBlank(mchNo)) {
                    continue;
                }
                // P-D3 P2：台账键按「商户租户 = 商户号」约定（裁决 20 模型）。租户只取分配行的
                // tenant_id，不猜租户；分配行缺租户或租户 ≠ 商户号（越约定）即跳过迁移并 warn 留痕。
                String tenantId = allocation.tenantId();
                if (isBlank(tenantId) || !tenantId.equals(mchNo)) {
                    log.warn("op=MAPPING_MIGRATE_PREVIEW result=SKIP_TENANT_CONVENTION sp_no={} "
                            + "source={} mch_no={} allocation_tenant={}",
                            spNo, source.sourceNo, mchNo, tenantId);
                    drafts.add(new MigrationDraft(tenantId, mchNo, spNo, source.channelCode,
                            source.sourceNo, null, null, scenes, "NEED_MANUAL",
                            "分配租户缺失或与商户号不一致（越约定），不猜租户"));
                    continue;
                }
                String channel = source.channelCode == null ? "" : source.channelCode;
                if (repository.selectActive(tenantId, mchNo, channel, source.sourceNo) != null) {
                    drafts.add(new MigrationDraft(mchNo, mchNo, spNo, channel, source.sourceNo,
                            null, null, scenes, "SKIP_EXISTS", "台账已存在"));
                    continue;
                }
                if (credential == null) {
                    drafts.add(new MigrationDraft(mchNo, mchNo, spNo, channel, source.sourceNo,
                            null, null, scenes, "NEED_MANUAL", "号源无生效凭证"));
                    continue;
                }
                if ("ALIPAY".equalsIgnoreCase(channel)) {
                    drafts.add(new MigrationDraft(mchNo, mchNo, spNo, channel, source.sourceNo,
                            null, null, scenes, "NEED_MANUAL",
                            "支付宝授权方 PID 未在凭证中，需人工补充"));
                    continue;
                }
                String channelMerchantId = credential.subMchId();
                if (isBlank(channelMerchantId)
                        || channelMerchantId.equals(credential.spMchId())) {
                    drafts.add(new MigrationDraft(mchNo, mchNo, spNo, channel, source.sourceNo,
                            null, null, scenes, "NEED_MANUAL",
                            "子商户号缺失或等于服务商号（红线 10）"));
                    continue;
                }
                drafts.add(new MigrationDraft(mchNo, mchNo, spNo, channel, source.sourceNo,
                        lastFourChars(channelMerchantId), credential.subAppId(), scenes,
                        "READY", null));
            }
        }
        return drafts;
    }

    /** P-D1：按预览执行迁移；需双人确认，已存在的行跳过。 */
    @Override
    @Transactional
    public MigrationResult migrateFromCredential(String spNo, Long confirmationId,
                                                 String operator) {
        if (dualConfirmationApi == null) {
            throw new BizException(CommonErrorCode.DEPENDENCY_UNAVAILABLE,
                    "双人确认服务未装配，禁止执行迁移");
        }
        dualConfirmationApi.assertConfirmed("CHANNEL_MAPPING_MIGRATE", spNo, confirmationId,
                operator);
        List<MigrationDraft> drafts = previewFromCredential(spNo);
        int migrated = 0;
        int skipped = 0;
        int needManual = 0;
        List<String> errors = new java.util.ArrayList<>();
        for (MigrationDraft draft : drafts) {
            if ("SKIP_EXISTS".equals(draft.status())) {
                skipped++;
                continue;
            }
            if (!"READY".equals(draft.status())) {
                needManual++;
                continue;
            }
            var credential = sourceCredentialService.activeCredential(spNo, draft.sourceNo())
                    .orElse(null);
            if (credential == null) {
                needManual++;
                continue;
            }
            try {
                register(new RegisterCommand(draft.tenantId(), draft.mchNo(), draft.spNo(),
                        draft.channelCode(), draft.sourceNo(), credential.subMchId(),
                        credential.subAppId(), null, "ACTIVE", draft.scenes(),
                        credential.appAuthToken(), null, operator));
                migrated++;
            } catch (RuntimeException e) {
                errors.add(draft.mchNo() + "/" + draft.sourceNo() + ": " + e.getMessage());
            }
        }
        return new MigrationResult(migrated, skipped, needManual, errors);
    }

    @Override
    @Transactional
    public void markStatusBySource(String tenantId, String mchNo, String channelCode,
                                   String sourceNo, String status) {
        ChannelMerchantMappingPO po = repository.selectActive(tenantId, mchNo,
                channelCode == null ? null : channelCode.toUpperCase(Locale.ROOT), sourceNo);
        if (po == null) {
            return;
        }
        repository.updateStatus(po.id, tenantId, status, null);
    }

    private ChannelMerchantMappingPO require(String tenantId, Long id) {
        if (tenantId == null || id == null) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        ChannelMerchantMappingPO po = repository.selectById(id);
        if (po == null || !tenantId.equals(po.tenantId)) {
            throw new BizException(CommonErrorCode.RESOURCE_NOT_FOUND);
        }
        return po;
    }

    private void validate(RegisterCommand command) {
        if (command == null || isBlank(command.tenantId()) || isBlank(command.mchNo())
                || isBlank(command.channelCode()) || isBlank(command.sourceNo())
                || isBlank(command.channelMerchantId())) {
            throw new BizException(CommonErrorCode.PARAM_MISSING,
                    "租户、商户、渠道、号源、渠道商户号不能为空");
        }
        if (!command.mchNo().equals(command.tenantId())) {
            // 裁决 20 模型：商户租户 = 商户号；不一致直接拒绝，避免脏数据再扩散
            throw new BizException(CommonErrorCode.PARAM_MISSING,
                    "商户租户与商户号不一致（模型要求 tenant_id = mch_no）");
        }
    }

    /** 号源必须属于该服务商（直连为商户自身租户）；防跨服务商挂靠。 */
    private void ensureSourceOwner(RegisterCommand command, String channel) {
        SourcePO source = sourceRepository.selectBySourceNo(command.sourceNo());
        if (source == null || !channel.equalsIgnoreCase(source.channelCode)) {
            throw new BizException(CommonErrorCode.RESOURCE_NOT_FOUND, "号源不存在或渠道不一致");
        }
        String expectedOwner = "0".equals(command.spNo()) || command.spNo() == null
                || command.spNo().isBlank() ? command.tenantId() : command.spNo();
        if (!expectedOwner.equals(source.ownerTenantId)) {
            throw new BizException(CommonErrorCode.NO_PERMISSION, "号源不属于该服务商");
        }
    }

    private ChannelMerchantMappingApi.MappingSnapshot toSnapshot(ChannelMerchantMappingPO po) {
        return new ChannelMerchantMappingApi.MappingSnapshot(po.tenantId, po.mchNo, po.spNo,
                po.channelCode, po.sourceNo,
                decryptIfPresent(po.tenantId, po.channelMerchantIdCipher), po.subAppid,
                po.authAppId, po.reportStatus, po.channelApplyState, parseScenes(po.scenesJson),
                decryptIfPresent(po.tenantId, po.appAuthTokenCipher), po.tokenStatus,
                po.tokenReExpiresAt, po.effectiveFrom, po.expireAt);
    }

    /** 盲索引：HMAC-SHA256(channel_code|id)，防止子商户号被字典枚举。 */
    private String blindIndex(String channel, String channelMerchantId) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(hashKey.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            byte[] digest = mac.doFinal((channel + "|" + channelMerchantId)
                    .getBytes(StandardCharsets.UTF_8));
            StringBuilder builder = new StringBuilder(64);
            for (byte value : digest) {
                builder.append(String.format("%02x", value));
            }
            return builder.toString();
        } catch (Exception e) {
            throw new IllegalStateException("channel mapping hash failed", e);
        }
    }

    private static String toScenesJson(Set<String> scenes) {
        if (scenes == null || scenes.isEmpty()) {
            return null;
        }
        return scenes.stream().map(s -> s.trim().toUpperCase(Locale.ROOT))
                .collect(java.util.stream.Collectors.toCollection(LinkedHashSet::new))
                .stream().map(s -> "\"" + s + "\"")
                .collect(java.util.stream.Collectors.joining(",", "[", "]"));
    }

    private static Set<String> parseScenes(String json) {
        if (json == null || json.isBlank()) {
            return Set.of();
        }
        String body = json.trim();
        if (body.startsWith("[")) {
            body = body.substring(1);
        }
        if (body.endsWith("]")) {
            body = body.substring(0, body.length() - 1);
        }
        Set<String> scenes = new LinkedHashSet<>();
        for (String item : body.split(",")) {
            String value = item.trim().replace("\"", "");
            if (!value.isBlank()) {
                scenes.add(value.toUpperCase(Locale.ROOT));
            }
        }
        return Set.copyOf(scenes);
    }

    private String encryptIfPresent(String tenantId, String plaintext) {
        return isBlank(plaintext) ? null : secretCipher.encrypt(tenantId, plaintext);
    }

    private String decryptIfPresent(String tenantId, String ciphertext) {
        return isBlank(ciphertext) ? null : secretCipher.decrypt(tenantId, ciphertext);
    }

    private static String operator(String value) {
        return isBlank(value) ? "system" : value;
    }

    private static String blankToNull(String value) {
        return isBlank(value) ? null : value.trim();
    }

    private static String lastFourChars(String value) {
        return value.length() <= 4 ? value : value.substring(value.length() - 4);
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }
}
