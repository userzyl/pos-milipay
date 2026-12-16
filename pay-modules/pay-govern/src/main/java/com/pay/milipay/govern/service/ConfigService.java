package com.pay.milipay.govern.service;

import com.pay.milipay.govern.repository.model.ConfigItemPO;

public interface ConfigService extends com.pay.milipay.contracts.govern.GovernApi {

    public record PublishCommand(String scopeType, String scopeRef, String configKey,
                                 String value, boolean hotReload, String changedBy, String reason) {
    }
    public ConfigItemPO publish(PublishCommand command);
    public java.util.OptionalLong platformSingleLimitFen();
    public ConfigItemPO rollback(String configKey, String scopeType, String scopeRef, long versionId);
}
