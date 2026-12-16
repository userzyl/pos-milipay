package com.pay.milipay.govern.service.impl;

import com.pay.milipay.govern.repository.Query;
import com.pay.milipay.govern.domain.config.ConfigLayerResolver;
import com.pay.milipay.govern.service.*;
import com.pay.milipay.common.error.BizException;
import com.pay.milipay.common.error.CommonErrorCode;
import com.pay.milipay.govern.repository.model.ConfigItemPO;
import com.pay.milipay.govern.repository.model.ConfigVersionPO;
import com.pay.milipay.govern.repository.ConfigItemRepository;
import com.pay.milipay.govern.repository.ConfigVersionRepository;
import java.util.UUID;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

/**
 * 配置发布与回滚（P2-12）：每次变更写 config_version；回滚把值恢复到变更前并标记。
 * 敏感值由调用方先经 SecretCipher 加密，本服务不打印值。
 */
@Service
@ConditionalOnProperty(prefix = "pay.govern", name = "enabled", havingValue = "true")
public class ConfigServiceImpl implements ConfigService, com.pay.milipay.contracts.govern.GovernApi {

    /** 平台单笔上限配置键（config_item ENV 层，值为整数分）。 */
    public static final String PLATFORM_SINGLE_LIMIT_KEY = "trade.platform.single_limit_fen";

    /** 退款自动批准上限（config_item ENV 层，MONEY_CENT；超过即双人审批）。 */
    public static final String REFUND_AUTO_APPROVE_KEY = "trade.refund.auto_approve_limit";

    private final ConfigItemRepository itemMapper;
    private final ConfigVersionRepository versionMapper;

    public ConfigServiceImpl(ConfigItemRepository itemMapper, ConfigVersionRepository versionMapper) {
        this.itemMapper = itemMapper;
        this.versionMapper = versionMapper;
    }

    public ConfigItemPO publish(PublishCommand command) {
        if (command == null || command.scopeType() == null || command.configKey() == null
                || command.changedBy() == null || command.reason() == null || command.reason().isBlank()) {
            throw new BizException(CommonErrorCode.PARAM_MISSING, "配置变更必须填写原因");
        }
        ConfigItemPO existing = itemMapper.selectOne(new Query<ConfigItemPO>()
                .eq("scope_type", command.scopeType())
                .eq("scope_ref", command.scopeRef() == null ? "" : command.scopeRef())
                .eq("config_key", command.configKey()).last("LIMIT 1"));
        String before = existing == null ? null : existing.configValue;
        ConfigItemPO item = existing == null ? new ConfigItemPO() : existing;
        item.configNo = existing == null
                ? "CF" + System.currentTimeMillis() + UUID.randomUUID().toString().substring(0, 4)
                : existing.configNo;
        item.scopeType = command.scopeType();
        item.scopeRef = command.scopeRef();
        item.configKey = command.configKey();
        item.configValue = command.value();
        item.hotReload = command.hotReload() ? 1 : 0;
        item.version = existing == null || existing.version == null ? 1 : existing.version + 1;
        item.status = "ACTIVE";
        if (existing == null) {
            itemMapper.insert(item);
        } else {
            itemMapper.updateById(item);
        }
        ConfigVersionPO version = new ConfigVersionPO();
        version.configKey = command.configKey();
        version.layer = command.scopeType();
        version.ownerKey = command.scopeRef() == null ? "" : command.scopeRef();
        version.beforeJson = before;
        version.afterJson = command.value();
        version.changedBy = command.changedBy();
        version.changeReason = command.reason();
        version.rolledBack = 0;
        versionMapper.insert(version);
        return item;
    }

    @Override
    public java.util.OptionalLong platformSingleLimitFen() {
        return positiveLong(PLATFORM_SINGLE_LIMIT_KEY);
    }

    @Override
    public java.util.OptionalLong refundAutoApproveLimitFen() {
        return positiveLong(REFUND_AUTO_APPROVE_KEY);
    }

    /**
     * 按 §15.3 四层口径解析（<b>环境 → 租户 → 渠道 → 场景，第一个命中</b>）。
     *
     * <p>原实现固定查 {@code scope_type='ENV'}，导致租户/渠道/场景级配置永不生效（DEV-23）。
     * 这里不改 {@code positiveLong} 的调用方签名，只替换取值来源。</p>
     */
    private java.util.OptionalLong positiveLong(String configKey) {
        ConfigLayerResolver resolver = new ConfigLayerResolver(
                key -> lookupScope("ENV", "", key),
                key -> lookupScope("TENANT", currentScopeRef("TENANT"), key),
                key -> lookupScope("CHANNEL", currentScopeRef("CHANNEL"), key),
                key -> lookupScope("SCENE", currentScopeRef("SCENE"), key));
        java.util.Optional<ConfigLayerResolver.Resolved> hit = resolver.resolve(configKey);
        if (hit.isEmpty()) {
            return java.util.OptionalLong.empty();
        }
        try {
            long value = Long.parseLong(hit.get().value().trim());
            return value > 0 ? java.util.OptionalLong.of(value) : java.util.OptionalLong.empty();
        } catch (NumberFormatException e) {
            return java.util.OptionalLong.empty();
        }
    }

    /** 单层取值：同层同键取最高版本；缺失/停用返回 empty（不抛错，交给上层继续降级）。 */
    private java.util.Optional<String> lookupScope(String scopeType, String scopeRef, String configKey) {
        ConfigItemPO item = itemMapper.selectOne(new Query<ConfigItemPO>()
                .eq("scope_type", scopeType)
                .eq("scope_ref", scopeRef == null ? "" : scopeRef)
                .eq("config_key", configKey)
                .eq("status", "ACTIVE").orderByDesc("version").last("LIMIT 1"));
        if (item == null || item.configValue == null || item.configValue.isBlank()) {
            return java.util.Optional.empty();
        }
        return java.util.Optional.of(item.configValue);
    }

    /**
     * 当前请求的层归属。没有显式上下文时返回空串（等价"该层无值"），
     * 避免把租户 A 的配置误读给租户 B。
     */
    private String currentScopeRef(String scopeType) {
        try {
            if ("TENANT".equals(scopeType)) {
                var principal = com.pay.milipay.isolation.context.TenantContext.current();
                return principal == null || principal.tenantId() == null ? "" : principal.tenantId();
            }
        } catch (RuntimeException ignored) {
            // 无租户上下文（平台任务/启动校验）按"该层无值"处理
        }
        return "";
    }

    /** 回滚到指定版本变更前的值；已回滚版本不可重复回滚。 */
    public ConfigItemPO rollback(String configKey, String scopeType, String scopeRef, long versionId) {
        ConfigVersionPO version = versionMapper.selectById(versionId);
        if (version == null || !version.configKey.equals(configKey)) {
            throw new BizException(CommonErrorCode.RESOURCE_NOT_FOUND);
        }
        if (version.rolledBack != null && version.rolledBack == 1) {
            throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION, "该版本已回滚");
        }
        ConfigItemPO item = itemMapper.selectOne(new Query<ConfigItemPO>()
                .eq("scope_type", scopeType)
                .eq("scope_ref", scopeRef == null ? "" : scopeRef)
                .eq("config_key", configKey).last("LIMIT 1"));
        if (item == null) {
            throw new BizException(CommonErrorCode.RESOURCE_NOT_FOUND);
        }
        item.configValue = version.beforeJson;
        item.version = (item.version == null ? 1 : item.version) + 1;
        itemMapper.updateById(item);
        version.rolledBack = 1;
        versionMapper.updateById(version);
        return item;
    }
}
