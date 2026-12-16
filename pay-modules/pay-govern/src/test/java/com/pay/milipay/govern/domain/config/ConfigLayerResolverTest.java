package com.pay.milipay.govern.domain.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;

/**
 * §15.3（第 3224 行）：环境 → 租户 → 渠道 → 场景，从高到低取第一个命中。
 *
 * <p>这组用例的核心目的就是<b>锁死顺序</b>：一旦有人把 SCENE 提到 ENV 前面，
 * 第一个用例就会红。</p>
 */
class ConfigLayerResolverTest {

    private static Map<String, String> layer(String... kv) {
        Map<String, String> map = new HashMap<>();
        for (int i = 0; i < kv.length; i += 2) {
            map.put(kv[i], kv[i + 1]);
        }
        return map;
    }

    private static ConfigLayerResolver resolver(Map<String, String> env, Map<String, String> tenant,
                                                Map<String, String> channel, Map<String, String> scene) {
        return new ConfigLayerResolver(
                key -> Optional.ofNullable(env.get(key)),
                key -> Optional.ofNullable(tenant.get(key)),
                key -> Optional.ofNullable(channel.get(key)),
                key -> Optional.ofNullable(scene.get(key)));
    }

    @Test
    void precedenceIsEnvThenTenantThenChannelThenScene() {
        // 顺序固定：ENV 在最前，SCENE 在最后（与 v1 计划写反的那版相反）
        assertThat(ConfigLayerResolver.precedence())
                .containsExactly(ConfigLayerResolver.Layer.ENV,
                        ConfigLayerResolver.Layer.TENANT,
                        ConfigLayerResolver.Layer.CHANNEL,
                        ConfigLayerResolver.Layer.SCENE);
    }

    @Test
    void envWinsOverAllOtherLayers() {
        // 四层都有值时，ENV 取第一个命中 —— 场景不得压掉环境
        ConfigLayerResolver subject = resolver(
                layer("k", "env"),
                layer("k", "tenant"),
                layer("k", "channel"),
                layer("k", "scene"));

        ConfigLayerResolver.Resolved hit = subject.require("k");

        assertThat(hit.value()).isEqualTo("env");
        assertThat(hit.source()).isEqualTo(ConfigLayerResolver.Layer.ENV);
    }

    @Test
    void tenantWinsWhenEnvMissing() {
        ConfigLayerResolver subject = resolver(
                layer(),
                layer("k", "tenant"),
                layer("k", "channel"),
                layer("k", "scene"));

        ConfigLayerResolver.Resolved hit = subject.require("k");

        assertThat(hit.value()).isEqualTo("tenant");
        assertThat(hit.source()).isEqualTo(ConfigLayerResolver.Layer.TENANT);
    }

    @Test
    void channelWinsWhenEnvAndTenantMissing() {
        ConfigLayerResolver subject = resolver(
                layer(),
                layer(),
                layer("k", "channel"),
                layer("k", "scene"));

        ConfigLayerResolver.Resolved hit = subject.require("k");

        assertThat(hit.value()).isEqualTo("channel");
        assertThat(hit.source()).isEqualTo(ConfigLayerResolver.Layer.CHANNEL);
    }

    @Test
    void sceneIsLastResort() {
        ConfigLayerResolver subject = resolver(layer(), layer(), layer(), layer("k", "scene"));

        ConfigLayerResolver.Resolved hit = subject.require("k");

        assertThat(hit.value()).isEqualTo("scene");
        assertThat(hit.source()).isEqualTo(ConfigLayerResolver.Layer.SCENE);
    }

    @Test
    void noMergeAcrossLayersFirstHitWinsEntirely() {
        // 取第一个命中的"整值"，不是逐层合并
        ConfigLayerResolver subject = resolver(
                layer("k", "100"),
                layer("k", "200"),
                layer(),
                layer());

        assertThat(subject.require("k").value()).isEqualTo("100");
    }

    @Test
    void missingEverywhereYieldsEmptyOnResolve() {
        ConfigLayerResolver subject = resolver(layer(), layer(), layer(), layer());

        assertThat(subject.resolve("k")).isEmpty();
    }

    @Test
    void missingEverywhereThrowsOnRequire() {
        // §15.3：没有默认值视为配置缺失，不得静默返回 0/null
        ConfigLayerResolver subject = resolver(layer(), layer(), layer(), layer());

        assertThatThrownBy(() -> subject.require("k"))
                .isInstanceOf(ConfigLayerResolver.ConfigMissingException.class)
                .hasMessageContaining("配置缺失");
    }

    @Test
    void blankValueIsTreatedAsMissingAndFallsThrough() {
        // 空串不算命中，继续尝试下一层；否则一个空配置会把真实值挡住
        ConfigLayerResolver subject = resolver(
                layer("k", "   "),
                layer("k", "tenant"),
                layer(),
                layer());

        ConfigLayerResolver.Resolved hit = subject.require("k");

        assertThat(hit.value()).isEqualTo("tenant");
        assertThat(hit.source()).isEqualTo(ConfigLayerResolver.Layer.TENANT);
    }

    @Test
    void nullValueIsTreatedAsMissing() {
        ConfigLayerResolver subject = new ConfigLayerResolver(
                key -> Optional.ofNullable(null),
                key -> Optional.of("tenant"),
                key -> Optional.empty(),
                key -> Optional.empty());

        assertThat(subject.require("k").source()).isEqualTo(ConfigLayerResolver.Layer.TENANT);
    }

    @Test
    void nullLookupFailsFast() {
        assertThatThrownBy(() -> new ConfigLayerResolver(null, k -> Optional.empty(),
                k -> Optional.empty(), k -> Optional.empty()))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("envLookup");
    }

    @Test
    void blankKeyIsRejected() {
        ConfigLayerResolver subject = resolver(layer(), layer(), layer(), layer());

        assertThatThrownBy(() -> subject.resolve("  "))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("配置键必填");
    }

    @Test
    void layerCodeRoundTrip() {
        assertThat(ConfigLayerResolver.Layer.of("env")).isEqualTo(ConfigLayerResolver.Layer.ENV);
        assertThat(ConfigLayerResolver.Layer.of("SCENE")).isEqualTo(ConfigLayerResolver.Layer.SCENE);
        assertThatThrownBy(() -> ConfigLayerResolver.Layer.of("GLOBAL"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("未知配置层");
    }

    @Test
    void differentKeysResolveIndependently() {
        ConfigLayerResolver subject = resolver(
                layer("a", "1"),
                layer("b", "2"),
                layer(),
                layer());

        assertThat(subject.require("a").source()).isEqualTo(ConfigLayerResolver.Layer.ENV);
        assertThat(subject.require("b").source()).isEqualTo(ConfigLayerResolver.Layer.TENANT);
    }
}
