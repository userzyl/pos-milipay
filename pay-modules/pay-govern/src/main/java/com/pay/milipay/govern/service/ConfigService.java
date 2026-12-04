package com.pay.milipay.govern.service;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.pay.milipay.common.error.BizException;
import com.pay.milipay.common.error.CommonErrorCode;
import com.pay.milipay.govern.entity.ConfigItemPO;
import com.pay.milipay.govern.entity.ConfigVersionPO;
import com.pay.milipay.govern.mapper.ConfigItemMapper;
import com.pay.milipay.govern.mapper.ConfigVersionMapper;
import java.util.UUID;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

/**
 * 配置发布与回滚（P2-12）：每次变更写 config_version；回滚把值恢复到变更前并标记。
 * 敏感值由调用方先经 SecretCipher 加密，本服务不打印值。
 */
@Service
@ConditionalOnProperty(prefix = "pay.govern", name = "enabled", havingValue = "true")
public class ConfigService {

    private final ConfigItemMapper itemMapper;
    private final ConfigVersionMapper versionMapper;

    public ConfigService(ConfigItemMapper itemMapper, ConfigVersionMapper versionMapper) {
        this.itemMapper = itemMapper;
        this.versionMapper = versionMapper;
    }

    public record PublishCommand(String scopeType, String scopeRef, String configKey,
                                 String value, boolean hotReload, String changedBy, String reason) {
    }

    public ConfigItemPO publish(PublishCommand command) {
        if (command == null || command.scopeType() == null || command.configKey() == null
                || command.changedBy() == null || command.reason() == null || command.reason().isBlank()) {
            throw new BizException(CommonErrorCode.PARAM_MISSING, "配置变更必须填写原因");
        }
        ConfigItemPO existing = itemMapper.selectOne(new QueryWrapper<ConfigItemPO>()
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

    /** 回滚到指定版本变更前的值；已回滚版本不可重复回滚。 */
    public ConfigItemPO rollback(String configKey, String scopeType, String scopeRef, long versionId) {
        ConfigVersionPO version = versionMapper.selectById(versionId);
        if (version == null || !version.configKey.equals(configKey)) {
            throw new BizException(CommonErrorCode.RESOURCE_NOT_FOUND);
        }
        if (version.rolledBack != null && version.rolledBack == 1) {
            throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION, "该版本已回滚");
        }
        ConfigItemPO item = itemMapper.selectOne(new QueryWrapper<ConfigItemPO>()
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
