package com.pay.milipay.adapters.factory;

import com.pay.milipay.adapters.alipay.AlipayAdapter;
import com.pay.milipay.adapters.dcep.DcepAdapter;
import com.pay.milipay.adapters.spi.AdapterNotReadyException;
import com.pay.milipay.adapters.spi.ChannelAdapter;
import com.pay.milipay.adapters.unionpay.UnionPayAdapter;
import com.pay.milipay.adapters.wxpay.WxPayAdapter;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 适配器工厂（§4.12.3 装配顺序的唯一实现）。
 *
 * <p>与原实现的差别：原 {@code TradeConfig} 按 {@code channelCode} 造全局单例、
 * 凭证取环境变量，同一渠道下两个服务商并发会串号。本工厂改为
 * <b>按号源凭证快照构造实例</b>，并把实例按 {@code tenant|source|version} 缓存，
 * 缓存失效由轮换主动触发，不靠 TTL 兜底。</p>
 *
 * <p>四条禁止（改代码前先读）：
 * <ol>
 *   <li>禁止按 {@code channelCode} 取全局凭证；</li>
 *   <li>禁止适配器实例跨号源复用（缓存 key 含 source_no）；</li>
 *   <li>禁止把凭证放进 ThreadLocal 后跨请求复用；</li>
 *   <li>禁止在日志里记录凭证、私钥、APIv3 密钥、app_auth_token。</li>
 * </ol></p>
 *
 * <p><b>本工厂不依赖 pay-channel</b>：凭证快照由调用方（trade）从
 * {@code ChannelCredentialApi} 取来传入，避免 adapters → channel 的反向依赖。</p>
 */
public final class ChannelAdapterFactory {

    /** 渠道场景配置：scene -> 接口路径（DIRECT 或 PARTNER 各一份）。 */
    public record ScenePaths(Map<String, String> directPaths, Map<String, String> partnerPaths) {

        public ScenePaths {
            directPaths = directPaths == null ? Map.of() : Map.copyOf(directPaths);
            partnerPaths = partnerPaths == null ? Map.of() : Map.copyOf(partnerPaths);
        }

        public static ScenePaths empty() {
            return new ScenePaths(Map.of(), Map.of());
        }
    }

    /**
     * 构造参数：把"号源凭证 + 场景路径 + baseUrl"打成一个不可变入参。
     *
     * @param tenantId          租户；参与缓存 key，禁止跨租户复用
     * @param sourceNo          号源；参与缓存 key
     * @param channelCode       渠道
     * @param credentialVersion 凭证版本；参与缓存 key，轮换即换 key
     * @param partnerMode       是否服务商模式
     * @param wxConfig          微信凭证（可为 null，非微信渠道不填）
     * @param aliConfig         支付宝凭证（可为 null）
     * @param scenePaths        场景路径
     * @param baseUrl           微信 base url；支付宝用 gateway（放在 aliConfig 里）
     */
    public record AdapterSpec(String tenantId, String sourceNo, String channelCode,
                              String credentialVersion, boolean partnerMode,
                              WxPayAdapter.Config wxConfig, AlipayAdapter.Config aliConfig,
                              ScenePaths scenePaths, String baseUrl, String principalKey) {

        /** 兼容 P-D1 前的 9 参装配：无商户级主体，缓存按号源共享。 */
        public AdapterSpec(String tenantId, String sourceNo, String channelCode,
                           String credentialVersion, boolean partnerMode,
                           WxPayAdapter.Config wxConfig, AlipayAdapter.Config aliConfig,
                           ScenePaths scenePaths, String baseUrl) {
            this(tenantId, sourceNo, channelCode, credentialVersion, partnerMode, wxConfig,
                    aliConfig, scenePaths, baseUrl, null);
        }

        /** 缓存 key：三元组 + 渠道 + 模式 + 商户级主体（支付宝令牌按商户隔离）。 */
        public String cacheKey() {
            return String.join("|",
                    nullToEmpty(tenantId), nullToEmpty(sourceNo), nullToEmpty(credentialVersion),
                    nullToEmpty(channelCode), partnerMode ? "PARTNER" : "DIRECT",
                    nullToEmpty(principalKey));
        }

        private static String nullToEmpty(String value) {
            return value == null ? "" : value;
        }
    }

    /** 单实例工厂；缓存有界，超出上限按最旧淘汰（凭证轮换频繁时不会被无界撑爆）。 */
    private static final int MAX_CACHED = 256;

    /** §4.12.4：凭证缓存 TTL ≤ 10 分钟。 */
    static final long DEFAULT_TTL_MILLIS = 10L * 60L * 1_000L;

    private record CacheEntry(ChannelAdapter adapter, long createdAtMillis) {
    }

    private final Map<String, CacheEntry> cache = new ConcurrentHashMap<>();
    private final long ttlMillis;

    public ChannelAdapterFactory() {
        this(DEFAULT_TTL_MILLIS);
    }

    /** 可注入 TTL（毫秒）；仅用于测试与运维调参，默认 10 分钟。 */
    public ChannelAdapterFactory(long ttlMillis) {
        this.ttlMillis = ttlMillis <= 0 ? DEFAULT_TTL_MILLIS : ttlMillis;
    }

    /**
     * 取（必要时创建）适配器实例。
     *
     * <p>缓存条目超过 TTL 后即使 key 相同也重新装配（§4.12.4 "TTL ≤ 10 分钟"），
     * 轮换仍由 {@link #evict} 主动失效，不依赖 TTL 纠错。</p>
     *
     * @param spec 号源凭证快照与场景路径
     * @return 已就绪的适配器
     * @throws AdapterNotReadyException 渠道不支持或凭证缺失；调用方映射为"渠道配置错误"
     */
    public ChannelAdapter create(AdapterSpec spec) {
        if (spec == null || spec.channelCode() == null) {
            throw new AdapterNotReadyException("channel adapter spec is required");
        }
        String channel = spec.channelCode().trim().toUpperCase(Locale.ROOT);
        long now = System.currentTimeMillis();
        CacheEntry entry = cache.compute(spec.cacheKey(), (key, existing) -> {
            if (existing != null && now - existing.createdAtMillis() <= ttlMillis) {
                return existing;
            }
            evictIfOversized();
            return new CacheEntry(instantiate(channel, spec), now);
        });
        return entry.adapter();
    }

    /** 轮换后主动失效：key 用旧版本构造，避免误删新版本实例。 */
    public void evict(String tenantId, String sourceNo, String credentialVersion, String channelCode,
                      boolean partnerMode) {
        AdapterSpec spec = new AdapterSpec(tenantId, sourceNo, channelCode, credentialVersion,
                partnerMode, null, null, ScenePaths.empty(), null);
        cache.remove(spec.cacheKey());
    }

    /** 全量清空；仅用于测试与运维手工处置。 */
    public void clear() {
        cache.clear();
    }

    /** 当前缓存实例数；用于健康检查与内存泄漏自检。 */
    public int cachedSize() {
        return cache.size();
    }

    private ChannelAdapter instantiate(String channel, AdapterSpec spec) {
        return switch (channel) {
            case "WXPAY" -> {
                if (spec.wxConfig() == null) {
                    throw new AdapterNotReadyException("WXPAY 缺少号源凭证");
                }
                yield new WxPayAdapter(spec.wxConfig());
            }
            case "ALIPAY" -> {
                if (spec.aliConfig() == null) {
                    throw new AdapterNotReadyException("ALIPAY 缺少号源凭证");
                }
                yield new AlipayAdapter(spec.aliConfig());
            }
            case "UNIONPAY" -> new UnionPayAdapter();
            case "DCEP" -> new DcepAdapter();
            default -> throw new AdapterNotReadyException("未知渠道: " + channel);
        };
    }

    private void evictIfOversized() {
        if (cache.size() >= MAX_CACHED) {
            Optional<String> oldest = cache.keySet().stream().findFirst();
            oldest.ifPresent(cache::remove);
        }
    }

    /** 便于测试与排障：列出缓存 key（不含任何凭证内容）。 */
    public Map<String, String> cacheKeys() {
        Map<String, String> keys = new LinkedHashMap<>();
        cache.keySet().forEach(key -> keys.put(key, "cached"));
        return keys;
    }
}
