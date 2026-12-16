package com.pay.milipay.merchant.service.impl;

import com.pay.milipay.merchant.repository.Query;
import com.pay.milipay.merchant.repository.Update;
import com.pay.milipay.merchant.service.*;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.pay.milipay.common.error.BizException;
import com.pay.milipay.common.error.CommonErrorCode;
import com.pay.milipay.merchant.repository.model.*;
import com.pay.milipay.merchant.repository.*;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.util.Set;

/**
 * 商户域 22 张表的通用管理服务（P2-03 收尾切片）。
 *
 * <p>统一做 tenant 谓词与 tenant_id 回填；app_secret 的 secret_cipher 永不返回。
 * 密钥轮换、费率确认书审批、注销四件套等专用流程仍需后续专用接口，不在通用 CRUD 中伪装完成。</p>
 */
@Service
@ConditionalOnProperty(prefix = "pay.merchant", name = "enabled", havingValue = "true")
public class MerchantEntityServiceImpl implements MerchantEntityService {

    private record Handler(com.pay.milipay.merchant.repository.BaseRepository<Object> mapper, Class<?> type, boolean secret) {
    }

    private final Map<String, Handler> registry = new LinkedHashMap<>();
    private final ObjectMapper objectMapper;
    private final MchAppRepository appRepository;
    private final AppSecretRepository secretRepository;

    public MerchantEntityServiceImpl(ObjectMapper objectMapper, SpProfileRepository spProfileMapper,
                                 SpContractRepository spContractMapper, SpDepositRepository spDepositMapper,
                                 SettlementAccountRepository settlementAccountMapper,
                                 AgentRelationRepository agentRelationMapper, PromoterRepository promoterMapper,
                                 PromoterRelationRepository promoterRelationMapper,
                                 ProfitRuleRepository profitRuleMapper, MchAppRepository mchAppMapper,
                                 AppSecretRepository appSecretMapper, RateVersionRepository rateVersionMapper,
                                 StoreRepository storeMapper, TerminalRepository terminalMapper,
                                 QrCodeRepository qrCodeMapper, MaterialVersionRepository materialVersionMapper,
                                 WebhookEndpointRepository webhookEndpointMapper,
                                 WebhookDeliveryRepository webhookDeliveryMapper,
                                 DirectProfileRepository directProfileMapper,
                                 CashierSessionRepository cashierSessionMapper,
                                 RateConfirmDocRepository rateConfirmDocMapper,
                                 MerchantLimitRepository merchantLimitMapper, MchChangeRepository mchChangeMapper) {
        this.objectMapper = objectMapper;
        this.appRepository = mchAppMapper;
        this.secretRepository = appSecretMapper;
        register("sp_profile", spProfileMapper, SpProfilePO.class, false);
        register("sp_contract", spContractMapper, SpContractPO.class, false);
        register("sp_deposit", spDepositMapper, SpDepositPO.class, false);
        register("settlement_account", settlementAccountMapper, SettlementAccountPO.class, false);
        register("agent_relation", agentRelationMapper, AgentRelationPO.class, false);
        register("promoter", promoterMapper, PromoterPO.class, false);
        register("promoter_relation", promoterRelationMapper, PromoterRelationPO.class, false);
        register("profit_rule", profitRuleMapper, ProfitRulePO.class, false);
        register("mch_app", mchAppMapper, MchAppPO.class, false);
        register("app_secret", appSecretMapper, AppSecretPO.class, true);
        register("rate_version", rateVersionMapper, RateVersionPO.class, false);
        register("store", storeMapper, StorePO.class, false);
        register("terminal", terminalMapper, TerminalPO.class, false);
        register("qr_code", qrCodeMapper, QrCodePO.class, false);
        register("material_version", materialVersionMapper, MaterialVersionPO.class, false);
        register("webhook_endpoint", webhookEndpointMapper, WebhookEndpointPO.class, false);
        register("webhook_delivery", webhookDeliveryMapper, WebhookDeliveryPO.class, false);
        register("direct_profile", directProfileMapper, DirectProfilePO.class, false);
        register("cashier_session", cashierSessionMapper, CashierSessionPO.class, false);
        register("rate_confirm_doc", rateConfirmDocMapper, RateConfirmDocPO.class, false);
        register("merchant_limit", merchantLimitMapper, MerchantLimitPO.class, false);
        register("mch_change", mchChangeMapper, MchChangePO.class, false);
    }

    @SuppressWarnings("unchecked")
    private void register(String name, com.pay.milipay.merchant.repository.BaseRepository<?> mapper, Class<?> type, boolean secret) {
        registry.put(name, new Handler((com.pay.milipay.merchant.repository.BaseRepository<Object>) mapper, type, secret));
    }

    public List<String> supportedTypes() {
        return List.copyOf(registry.keySet());
    }

    @SuppressWarnings("unchecked")
    public List<?> list(String type, String tenantId) {
        Handler handler = require(type);
        Query<Object> query = new Query<Object>().eq("tenant_id", tenantId).orderByDesc("id");
        List<Object> rows = handler.mapper().selectList(query);
        if (handler.secret()) {
            rows.forEach(row -> setField(row, "secretCipher", null));
        }
        maskSensitiveFields(type, rows);
        return rows;
    }

    /** 商户端可写字段白名单；status/mchNo/appId 等敏感字段只允许专用动作修改。 */
    private static final java.util.Map<String, Set<String>> WRITE_WHITELIST = java.util.Map.of(
            "store", Set.of("id", "storeNo", "storeName", "address", "businessHours", "appId"),
            "terminal", Set.of("id", "terminalNo", "storeNo", "deviceType", "snCipher"),
            "mch_app", Set.of("id", "appId", "appName", "notifyUrl", "ipWhitelist",
                    "sceneCodes", "signType"));

    /** SEC-03：费率/分润/限额/结算账户/服务商档案只能走专用服务，禁止通用 CRUD 直写。 */
    private static final Set<String> DEDICATED_ONLY = Set.of(
            "sp_profile", "sp_contract", "sp_deposit", "settlement_account",
            "profit_rule", "rate_version", "merchant_limit", "direct_profile",
            "agent_relation", "promoter", "promoter_relation", "rate_confirm_doc");

    @Transactional(transactionManager = "tenantTransactionManager", rollbackFor = Exception.class)
    public Object save(String type, Map<String, Object> body, String tenantId) {
        Handler handler = require(type);
        if (DEDICATED_ONLY.contains(type)) {
            throw new BizException(CommonErrorCode.NO_PERMISSION,
                    "该实体只允许专用接口维护: " + type);
        }
        if ("app_secret".equals(type)) {
            // 密钥只能经 AppCredentialService 生成/轮换：禁止通用 CRUD 写入明文或密文，避免绕过加密
            throw new BizException(CommonErrorCode.NO_PERMISSION, "应用密钥请使用生成/轮换接口");
        }
        Map<String, Object> safe = new java.util.LinkedHashMap<>(body == null ? Map.of() : body);
        Set<String> allowed = WRITE_WHITELIST.get(type);
        if (allowed != null) {
            safe.keySet().retainAll(allowed);
        }
        Object entity = objectMapper.convertValue(safe, handler.type());
        Object id = getField(entity, "id");
        if (id == null) {
            setField(entity, "tenantId", tenantId);
            if ("store".equals(type) || "terminal".equals(type) || "mch_app".equals(type)) {
                setField(entity, "mchNo", tenantId);
            }
            handler.mapper().insert(entity);
        } else {
            // 先按 tenant+id 锁定读取；跨租户/不存在一律同形 404，禁止仅覆盖 tenant_id。
            @SuppressWarnings("unchecked")
            Object existing = handler.mapper().selectOne((Query<Object>) (Query<?>) new Query<>()
                    .eq("id", id).eq("tenant_id", tenantId).last("FOR UPDATE"));
            if (existing == null) {
                throw new BizException(CommonErrorCode.RESOURCE_NOT_FOUND);
            }
            setField(entity, "tenantId", tenantId);
            updateTenant(handler, entity, tenantId);
        }
        if (handler.secret()) setField(entity, "secretCipher", null);
        maskSensitiveFields(type, List.of(entity));
        return entity;
    }

    /**
     * M-10：结算账户的户名/账号密文与哈希只写不读，列表/保存响应统一裁剪，仅保留掩码。
     */
    private void maskSensitiveFields(String type, List<?> rows) {
        if (!"settlement_account".equals(type)) {
            return;
        }
        rows.forEach(row -> {
            setField(row, "accountNameCipher", null);
            setField(row, "accountNoCipher", null);
            setField(row, "accountNoHash", null);
        });
    }

    @Override
    @Transactional(transactionManager = "tenantTransactionManager", rollbackFor = Exception.class)
    @SuppressWarnings("unchecked")
    public Object updateStatus(String type, Object id, String tenantId, String status) {
        if (!("store".equals(type) || "mch_app".equals(type))) {
            throw new BizException(CommonErrorCode.NO_PERMISSION, "仅门店/应用支持状态动作");
        }
        if (!"DISABLED".equals(status) && !"ACTIVE".equals(status)) {
            throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION, "状态非法: " + status);
        }
        Handler handler = require(type);
        Object existing = handler.mapper().selectOne((Query<Object>) (Query<?>) new Query<>()
                .eq("id", id).eq("tenant_id", tenantId).last("FOR UPDATE"));
        if (existing == null) {
            throw new BizException(CommonErrorCode.RESOURCE_NOT_FOUND);
        }
        setField(existing, "status", status);
        updateTenant(handler, existing, tenantId);
        return existing;
    }

    @Override
    @Transactional(transactionManager = "tenantTransactionManager", rollbackFor = Exception.class)
    public Object updateAppStatus(String tenantId, String appId, String status) {
        if (!"DISABLED".equals(status) && !"ACTIVE".equals(status)) {
            throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION, "状态非法: " + status);
        }
        MchAppPO app = appRepository.selectOne(new Query<MchAppPO>()
                .eq("tenant_id", tenantId).eq("app_id", appId).last("FOR UPDATE"));
        if (app == null) {
            throw new BizException(CommonErrorCode.RESOURCE_NOT_FOUND);
        }
        app.status = status;
        appRepository.update(app, new Update<MchAppPO>().eq("id", app.id).eq("tenant_id", app.tenantId));
        return app;
    }

    @Override
    @Transactional(transactionManager = "tenantTransactionManager", rollbackFor = Exception.class)
    @SuppressWarnings("unchecked")
    public Object unbindTerminal(Object id, String tenantId) {
        Handler handler = require("terminal");
        Object existing = handler.mapper().selectOne((Query<Object>) (Query<?>) new Query<>()
                .eq("id", id).eq("tenant_id", tenantId).last("FOR UPDATE"));
        if (existing == null) {
            throw new BizException(CommonErrorCode.RESOURCE_NOT_FOUND);
        }
        handler.mapper().update(existing, (Update<Object>) (Update<?>) new Update<>()
                .set("store_no", null).set("status", "DISABLED")
                .eq("id", id).eq("tenant_id", tenantId));
        setField(existing, "status", "DISABLED");
        return existing;
    }

    /** 商户应用列表：附加当前有效密钥末 4 位，不回显密文。 */
    @Override
    public List<Map<String, Object>> listApps(String tenantId) {
        if (tenantId == null || tenantId.isBlank()) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        List<MchAppPO> apps = appRepository.selectList(new Query<MchAppPO>()
                .eq("tenant_id", tenantId).orderByAsc("id"));
        List<Map<String, Object>> result = new java.util.ArrayList<>();
        for (MchAppPO app : apps) {
            Map<String, Object> view = new LinkedHashMap<>();
            view.put("id", app.id);
            view.put("appId", app.appId);
            view.put("mchNo", app.mchNo);
            view.put("appName", app.appName);
            view.put("status", app.status);
            view.put("signType", app.signType);
            view.put("notifyUrl", app.notifyUrl);
            AppSecretPO secret = secretRepository.selectOne(new Query<AppSecretPO>()
                    .eq("tenant_id", tenantId).eq("app_id", app.appId)
                    .in("status", "ACTIVE", "ROTATING")
                    .orderByDesc("id").last("LIMIT 1"));
            view.put("secretTail", secret == null ? null : secret.secretTail);
            result.add(view);
        }
        return result;
    }

    private Handler require(String type) {
        Handler handler = registry.get(type);
        if (handler == null) throw new BizException(CommonErrorCode.RESOURCE_NOT_FOUND);
        return handler;
    }

    private void updateTenant(Handler handler, Object entity, String tenantId) {
        handler.mapper().update(entity, new Update<Object>()
                .eq("id", getField(entity, "id")).eq("tenant_id", tenantId));
    }

    private void setField(Object target, String name, Object value) {
        try {
            target.getClass().getField(name).set(target, value);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("field " + name + " missing", e);
        }
    }

    private Object getField(Object target, String name) {
        try {
            return target.getClass().getField(name).get(target);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("field " + name + " missing", e);
        }
    }
}
