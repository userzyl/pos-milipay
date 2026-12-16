package com.pay.milipay.contracts.config;

import java.util.Optional;
import java.util.OptionalLong;

/**
 * 分层配置只读契约（F01 / F06 / S09）：租户覆盖优先，其次平台默认。
 */
public interface PlatformConfigApi {

    String CONTRACT_VERSION = "v1";

    /**
     * 读取生效配置：先 TENANT(owner_key=tenantId)，再 ENV(owner_key='*')。
     *
     * @param key      配置键，如 recon.dual_review_threshold_fen
     * @param tenantId 租户；为空表示只读平台默认
     * @return 值（JSON 文本），未配置返回 empty
     */
    Optional<String> value(String key, String tenantId);

    /** 读取长整型配置；解析失败/未配置返回 empty。 */
    default OptionalLong valueAsLong(String key, String tenantId) {
        Optional<String> raw = value(key, tenantId);
        if (raw.isEmpty()) {
            return OptionalLong.empty();
        }
        try {
            return OptionalLong.of(Long.parseLong(raw.get().trim()));
        } catch (RuntimeException e) {
            return OptionalLong.empty();
        }
    }
}
