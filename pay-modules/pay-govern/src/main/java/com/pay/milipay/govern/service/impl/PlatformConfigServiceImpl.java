package com.pay.milipay.govern.service.impl;

import com.pay.milipay.contracts.config.PlatformConfigApi;
import com.pay.milipay.govern.mapper.PlatformConfigMapper;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

/**
 * 分层配置实现（F01）：TENANT 覆盖优先，ENV 默认兜底；带 60 秒进程缓存。
 */
@Service
@ConditionalOnProperty(prefix = "pay.govern", name = "enabled", havingValue = "true")
public class PlatformConfigServiceImpl implements PlatformConfigApi {

    private static final long TTL_MILLIS = TimeUnit.SECONDS.toMillis(60);

    private final PlatformConfigMapper mapper;
    private final ConcurrentHashMap<String, CacheEntry> cache = new ConcurrentHashMap<>();

    public PlatformConfigServiceImpl(PlatformConfigMapper mapper) {
        this.mapper = mapper;
    }

    @Override
    public Optional<String> value(String key, String tenantId) {
        if (key == null || key.isBlank()) {
            return Optional.empty();
        }
        long now = System.currentTimeMillis();
        if (tenantId != null && !tenantId.isBlank()) {
            Optional<String> tenantValue = cached("TENANT|" + tenantId + "|" + key, now,
                    () -> mapper.selectEffective("TENANT", tenantId, key));
            if (tenantValue.isPresent()) {
                return tenantValue;
            }
        }
        return cached("ENV|*|" + key, now, () -> mapper.selectEffective("ENV", "*", key));
    }

    private Optional<String> cached(String cacheKey, long now, Loader loader) {
        CacheEntry entry = cache.get(cacheKey);
        if (entry != null && entry.expireAt > now) {
            return Optional.ofNullable(entry.value);
        }
        String value = loader.load();
        cache.put(cacheKey, new CacheEntry(value, now + TTL_MILLIS));
        return Optional.ofNullable(value);
    }

    @FunctionalInterface
    private interface Loader {
        String load();
    }

    private record CacheEntry(String value, long expireAt) {
    }
}
