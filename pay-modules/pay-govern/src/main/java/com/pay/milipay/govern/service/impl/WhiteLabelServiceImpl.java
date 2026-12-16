package com.pay.milipay.govern.service.impl;

import com.pay.milipay.common.error.BizException;
import com.pay.milipay.common.error.CommonErrorCode;
import com.pay.milipay.govern.domain.branding.DomainBindingRules;
import com.pay.milipay.govern.domain.branding.WhiteLabelLayers;
import com.pay.milipay.govern.repository.Query;
import com.pay.milipay.govern.repository.TenantDomainBindingRepository;
import com.pay.milipay.govern.repository.TenantWhiteLabelRepository;
import com.pay.milipay.govern.repository.model.TenantDomainBindingPO;
import com.pay.milipay.govern.repository.model.TenantWhiteLabelPO;
import com.pay.milipay.govern.service.WhiteLabelService;
import java.time.LocalDateTime;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * §3.10 B-29 白标实现。
 *
 * <p>取值与校验规则在 {@link WhiteLabelLayers} / {@link DomainBindingRules}，
 * 本类只负责读写与组装。逐字段继承的实现在域名层，不在这里重复。</p>
 */
@Service
@ConditionalOnProperty(prefix = "pay.govern", name = "enabled", havingValue = "true")
public class WhiteLabelServiceImpl implements WhiteLabelService {

    private final TenantWhiteLabelRepository whiteLabelRepository;
    private final TenantDomainBindingRepository domainRepository;

    public WhiteLabelServiceImpl(TenantWhiteLabelRepository whiteLabelRepository,
                                 TenantDomainBindingRepository domainRepository) {
        this.whiteLabelRepository = whiteLabelRepository;
        this.domainRepository = domainRepository;
    }

    @Override
    @Transactional(transactionManager = "tenantTransactionManager", rollbackFor = Exception.class)
    public void saveLayer(String tenantId, WhiteLabelLayers.Level level, String ownerNo,
                          Map<WhiteLabelLayers.Field, String> values, String operator) {
        if (tenantId == null || tenantId.isBlank() || level == null) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        TenantWhiteLabelPO po = findLayer(tenantId, level, ownerNo);
        if (po == null) {
            po = new TenantWhiteLabelPO();
            po.tenantId = tenantId;
            po.level = level.name();
            po.ownerNo = ownerNo == null ? "0" : ownerNo;
            po.enabled = level == WhiteLabelLayers.Level.PLATFORM ? 1 : 0;
            po.createdBy = operator;
        }
        if (values != null) {
            for (Map.Entry<WhiteLabelLayers.Field, String> entry : values.entrySet()) {
                WhiteLabelLayers.Field field = entry.getKey();
                // 越界配置直接拒绝，不静默忽略（第 559–563 行）
                WhiteLabelLayers.assertWritable(level, field);
                applyField(po, field, entry.getValue());
            }
        }
        po.updatedBy = operator;
        if (po.id == null) {
            whiteLabelRepository.insert(po);
        } else {
            whiteLabelRepository.updateById(po);
        }
    }

    @Override
    public WhiteLabelLayers.Layer layerOf(String tenantId, WhiteLabelLayers.Level level,
                                          String ownerNo) {
        TenantWhiteLabelPO po = findLayer(tenantId, level, ownerNo);
        if (po == null) {
            return WhiteLabelLayers.Layer.empty();
        }
        Map<WhiteLabelLayers.Field, String> values = new EnumMap<>(WhiteLabelLayers.Field.class);
        put(values, WhiteLabelLayers.Field.LOGO, po.logoUrl);
        put(values, WhiteLabelLayers.Field.THEME_COLOR, po.themeColor);
        put(values, WhiteLabelLayers.Field.SERVICE_PHONE, po.servicePhone);
        put(values, WhiteLabelLayers.Field.AGREEMENT_URL, po.agreementUrl);
        put(values, WhiteLabelLayers.Field.STORE_NAME, po.storeName);
        put(values, WhiteLabelLayers.Field.RECEIPT_TITLE, po.receiptTitle);
        put(values, WhiteLabelLayers.Field.CASHIER_LOGO, po.cashierLogoUrl);
        return WhiteLabelLayers.Layer.of(values);
    }

    @Override
    public Map<WhiteLabelLayers.Field, WhiteLabelLayers.Resolved> resolve(String tenantId,
                                                                          String spNo) {
        WhiteLabelLayers.Stack stack = new WhiteLabelLayers.Stack(
                layerOf(tenantId, WhiteLabelLayers.Level.PLATFORM, "0"),
                layerOf(tenantId, WhiteLabelLayers.Level.SP, spNo),
                layerOf(tenantId, WhiteLabelLayers.Level.MCH, tenantId));
        return WhiteLabelLayers.resolveAll(stack);
    }

    @Override
    @Transactional(transactionManager = "tenantTransactionManager", rollbackFor = Exception.class)
    public void setEnabled(String tenantId, String level, String ownerNo, boolean enabled,
                           String operator) {
        WhiteLabelLayers.Level parsed = WhiteLabelLayers.Level.valueOf(level);
        TenantWhiteLabelPO po = findLayer(tenantId, parsed, ownerNo);
        if (po == null) {
            throw new BizException(CommonErrorCode.RESOURCE_NOT_FOUND, "白标配置不存在");
        }
        po.enabled = enabled ? 1 : 0;
        po.updatedBy = operator;
        whiteLabelRepository.updateById(po);
    }

    @Override
    @Transactional(transactionManager = "tenantTransactionManager", rollbackFor = Exception.class)
    public void bindDomain(String tenantId, String domain, DomainBindingRules.DomainType type,
                           boolean isPlatformPrimaryDomain, String proof, String operator) {
        DomainBindingRules.assertDomainFormat(domain);
        // 第 567 行：渠道回调永不用租户域
        DomainBindingRules.assertCallbackUsesPlatformDomain(type, isPlatformPrimaryDomain);
        TenantDomainBindingPO existing = findDomain(domain);
        if (existing != null && !existing.tenantId.equals(tenantId)) {
            throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION,
                    "域名已被其它租户占用: " + domain);
        }
        TenantDomainBindingPO po = existing == null ? new TenantDomainBindingPO() : existing;
        po.tenantId = tenantId;
        po.domain = domain;
        po.domainType = type.name();
        po.verifyStep = existing == null ? DomainBindingRules.VerifyStep.NONE.name()
                : existing.verifyStep;
        po.ownershipProof = proof;
        po.status = "PENDING";
        po.createdBy = existing == null ? operator : po.createdBy;
        po.updatedBy = operator;
        if (existing == null) {
            domainRepository.insert(po);
        } else {
            domainRepository.updateById(po);
        }
    }

    @Override
    @Transactional(transactionManager = "tenantTransactionManager", rollbackFor = Exception.class)
    public void advanceDomain(String tenantId, String domain, DomainBindingRules.VerifyStep to,
                              String reviewer, String operator) {
        TenantDomainBindingPO po = findDomain(domain);
        if (po == null || !po.tenantId.equals(tenantId)) {
            throw new BizException(CommonErrorCode.RESOURCE_NOT_FOUND, "域名绑定不存在: " + domain);
        }
        DomainBindingRules.VerifyStep done = po.verifyStep == null
                ? DomainBindingRules.VerifyStep.NONE
                : DomainBindingRules.VerifyStep.valueOf(po.verifyStep);
        // 四步缺一不可，跳步直接拒绝（第 567 行）
        DomainBindingRules.assertStepInOrder(done, to);
        LocalDateTime now = LocalDateTime.now();
        switch (to) {
            case DNS -> po.dnsCheckedAt = now;
            case CERT -> po.certIssuedAt = now;
            case REVIEW -> {
                po.reviewedBy = reviewer;
                po.reviewedAt = now;
            }
            default -> {
            }
        }
        po.verifyStep = to.name();
        po.status = to == DomainBindingRules.VerifyStep.REVIEW ? "VERIFIED" : "PENDING";
        po.updatedBy = operator;
        domainRepository.updateById(po);
    }

    @Override
    public boolean domainUsable(String tenantId, String domain) {
        TenantDomainBindingPO po = findDomain(domain);
        if (po == null || !po.tenantId.equals(tenantId)) {
            return false;
        }
        DomainBindingRules.VerifyStep step = po.verifyStep == null
                ? DomainBindingRules.VerifyStep.NONE
                : DomainBindingRules.VerifyStep.valueOf(po.verifyStep);
        return DomainBindingRules.fullyVerified(step) || "SUB".equals(po.domainType);
    }

    private TenantWhiteLabelPO findLayer(String tenantId, WhiteLabelLayers.Level level,
                                         String ownerNo) {
        List<TenantWhiteLabelPO> rows = whiteLabelRepository.selectList(
                new Query<TenantWhiteLabelPO>()
                        .eq("tenant_id", tenantId)
                        .eq("level", level.name())
                        .eq("owner_no", ownerNo == null ? "0" : ownerNo));
        return rows.isEmpty() ? null : rows.get(0);
    }

    private TenantDomainBindingPO findDomain(String domain) {
        List<TenantDomainBindingPO> rows = domainRepository.selectList(
                new Query<TenantDomainBindingPO>().eq("domain", domain));
        return rows.isEmpty() ? null : rows.get(0);
    }

    private static void applyField(TenantWhiteLabelPO po, WhiteLabelLayers.Field field,
                                   String value) {
        switch (field) {
            case LOGO -> po.logoUrl = value;
            case THEME_COLOR -> po.themeColor = WhiteLabelLayers.normalizeThemeColor(value)
                    .orElse(null);
            case SERVICE_PHONE -> po.servicePhone = value;
            case AGREEMENT_URL -> po.agreementUrl = value;
            case STORE_NAME -> po.storeName = value;
            case RECEIPT_TITLE -> po.receiptTitle = value;
            case CASHIER_LOGO -> po.cashierLogoUrl = value;
            default -> {
            }
        }
    }

    private static void put(Map<WhiteLabelLayers.Field, String> values,
                            WhiteLabelLayers.Field field, String value) {
        if (value != null && !value.isBlank()) {
            values.put(field, value);
        }
    }
}
