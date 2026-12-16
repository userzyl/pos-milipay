package com.pay.milipay.govern.domain.config;

import java.util.List;
import java.util.Optional;
import java.util.function.Function;

/**
 * §15.3 配置四层解析（第 3224 行口径）：
 * <b>环境 → 租户 → 渠道 → 场景，从高到低取第一个命中</b>，全部未命中用环境默认；
 * 没有默认值视为配置缺失（启动校验即失败）。
 *
 * <p>两个容易写反的点，这里固化下来：
 * <ul>
 *   <li>顺序是 ENV 在<b>最前</b>，不是"场景最具体所以优先"。场景一配就压掉环境/租户/渠道
 *       会让"平台级开关"失效，与文档相反。</li>
 *   <li>是<b>取第一个命中</b>，不是"逐层合并后覆盖"。合并会造出文档里不存在的混合值，
 *       排查时无法回答"这个值到底来自哪一层"。</li>
 * </ul></p>
 *
 * <p>本类不碰数据库：每层用一个 {@code Function<String, Optional<String>>} 取值，
 * 便于单测覆盖优先级，也避免把"层顺序"散落到 SQL 里。</p>
 */
public final class ConfigLayerResolver {

    /** 解析顺序即声明顺序，禁止调用方重排。 */
    public enum Layer {
        ENV("ENV", "环境"),
        TENANT("TENANT", "租户"),
        CHANNEL("CHANNEL", "渠道"),
        SCENE("SCENE", "场景");

        private final String code;
        private final String label;

        Layer(String code, String label) {
            this.code = code;
            this.label = label;
        }

        public String code() {
            return code;
        }

        public String label() {
            return label;
        }

        public static Layer of(String code) {
            for (Layer layer : values()) {
                if (layer.code.equalsIgnoreCase(code)) {
                    return layer;
                }
            }
            throw new IllegalArgumentException("未知配置层: " + code);
        }
    }

    /** 命中结果：值与来源层一起返回，便于"这个值来自哪层"的可解释性。 */
    public record Resolved(String configKey, String value, Layer source) {
    }

    private final Function<String, Optional<String>> envLookup;
    private final Function<String, Optional<String>> tenantLookup;
    private final Function<String, Optional<String>> channelLookup;
    private final Function<String, Optional<String>> sceneLookup;

    public ConfigLayerResolver(Function<String, Optional<String>> envLookup,
                               Function<String, Optional<String>> tenantLookup,
                               Function<String, Optional<String>> channelLookup,
                               Function<String, Optional<String>> sceneLookup) {
        this.envLookup = requireNonNull(envLookup, "envLookup");
        this.tenantLookup = requireNonNull(tenantLookup, "tenantLookup");
        this.channelLookup = requireNonNull(channelLookup, "channelLookup");
        this.sceneLookup = requireNonNull(sceneLookup, "sceneLookup");
    }

    /** 按 ENV → TENANT → CHANNEL → SCENE 顺序取第一个命中；全未命中返回 empty。 */
    public Optional<Resolved> resolve(String configKey) {
        if (configKey == null || configKey.isBlank()) {
            throw new IllegalArgumentException("配置键必填");
        }
        for (Layer layer : Layer.values()) {
            Optional<String> hit = lookup(layer).apply(configKey);
            if (hit.isPresent() && hit.get() != null && !hit.get().isBlank()) {
                return Optional.of(new Resolved(configKey, hit.get(), layer));
            }
        }
        return Optional.empty();
    }

    /**
     * 取不到的语义（§15.3）：<b>没有默认值视为配置缺失</b>，不得静默返回 0/false/null。
     *
     * @throws ConfigMissingException 四层全未命中
     */
    public Resolved require(String configKey) {
        return resolve(configKey).orElseThrow(() -> new ConfigMissingException(configKey));
    }

    /** 布局用：便于日志与控制台展示"从高到低"的层序列。 */
    public static List<Layer> precedence() {
        return List.of(Layer.values());
    }

    private Function<String, Optional<String>> lookup(Layer layer) {
        return switch (layer) {
            case ENV -> envLookup;
            case TENANT -> tenantLookup;
            case CHANNEL -> channelLookup;
            case SCENE -> sceneLookup;
        };
    }

    private static <T> T requireNonNull(T value, String name) {
        if (value == null) {
            throw new IllegalArgumentException(name + " 不能为空");
        }
        return value;
    }

    /** 配置缺失（非"非法值"）：与参数错误分开，便于启动校验或告警区分。 */
    public static class ConfigMissingException extends RuntimeException {
        private final String configKey;

        public ConfigMissingException(String configKey) {
            super("配置缺失（四层均未命中且无环境默认）: " + configKey);
            this.configKey = configKey;
        }

        public String configKey() {
            return configKey;
        }
    }
}
