package com.pay.milipay.merchant.service;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.pay.milipay.common.error.BizException;
import com.pay.milipay.common.error.CommonErrorCode;
import com.pay.milipay.merchant.entity.*;
import com.pay.milipay.merchant.mapper.*;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

/**
 * 商户域 22 张表的通用管理服务（P2-03 收尾切片）。
 *
 * <p>统一做 tenant 谓词与 tenant_id 回填；app_secret 的 secret_cipher 永不返回。
 * 密钥轮换、费率确认书审批、注销四件套等专用流程仍需后续专用接口，不在通用 CRUD 中伪装完成。</p>
 */
@Service
@ConditionalOnProperty(prefix = "pay.merchant", name = "enabled", havingValue = "true")
public class MerchantEntityService {

    private record Handler(BaseMapper<Object> mapper, Class<?> type, boolean secret) {
    }

    private final Map<String, Handler> registry = new LinkedHashMap<>();
    private final ObjectMapper objectMapper;

    public MerchantEntityService(ObjectMapper objectMapper, SpProfileMapper spProfileMapper,
                                 SpContractMapper spContractMapper, SpDepositMapper spDepositMapper,
                                 SettlementAccountMapper settlementAccountMapper,
                                 AgentRelationMapper agentRelationMapper, PromoterMapper promoterMapper,
                                 PromoterRelationMapper promoterRelationMapper,
                                 ProfitRuleMapper profitRuleMapper, MchAppMapper mchAppMapper,
                                 AppSecretMapper appSecretMapper, RateVersionMapper rateVersionMapper,
                                 StoreMapper storeMapper, TerminalMapper terminalMapper,
                                 QrCodeMapper qrCodeMapper, MaterialVersionMapper materialVersionMapper,
                                 WebhookEndpointMapper webhookEndpointMapper,
                                 WebhookDeliveryMapper webhookDeliveryMapper,
                                 DirectProfileMapper directProfileMapper,
                                 CashierSessionMapper cashierSessionMapper,
                                 RateConfirmDocMapper rateConfirmDocMapper,
                                 MerchantLimitMapper merchantLimitMapper, MchChangeMapper mchChangeMapper) {
        this.objectMapper = objectMapper;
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
    private void register(String name, BaseMapper<?> mapper, Class<?> type, boolean secret) {
        registry.put(name, new Handler((BaseMapper<Object>) mapper, type, secret));
    }

    public List<String> supportedTypes() {
        return List.copyOf(registry.keySet());
    }

    @SuppressWarnings("unchecked")
    public List<?> list(String type, String tenantId) {
        Handler handler = require(type);
        QueryWrapper<Object> query = new QueryWrapper<Object>().eq("tenant_id", tenantId).orderByDesc("id");
        List<Object> rows = handler.mapper().selectList(query);
        if (handler.secret()) {
            rows.forEach(row -> setField(row, "secretCipher", null));
        }
        return rows;
    }

    public Object save(String type, Map<String, Object> body, String tenantId) {
        Handler handler = require(type);
        if ("app_secret".equals(type)) {
            // 密钥只能经 AppCredentialService 生成/轮换：禁止通用 CRUD 写入明文或密文，避免绕过加密
            throw new BizException(CommonErrorCode.NO_PERMISSION, "应用密钥请使用生成/轮换接口");
        }
        Object entity = objectMapper.convertValue(body, handler.type());
        setField(entity, "tenantId", tenantId);
        Object id = getField(entity, "id");
        if (id == null) handler.mapper().insert(entity); else handler.mapper().updateById(entity);
        if (handler.secret()) setField(entity, "secretCipher", null);
        return entity;
    }

    private Handler require(String type) {
        Handler handler = registry.get(type);
        if (handler == null) throw new BizException(CommonErrorCode.RESOURCE_NOT_FOUND);
        return handler;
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
