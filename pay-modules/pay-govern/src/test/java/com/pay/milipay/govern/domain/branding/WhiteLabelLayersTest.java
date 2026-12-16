package com.pay.milipay.govern.domain.branding;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.pay.milipay.common.error.BizException;
import java.util.EnumMap;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** §3.10 B-29：白标三级<b>逐字段</b>继承（不是整层取第一个非空）。 */
class WhiteLabelLayersTest {

    private static WhiteLabelLayers.Layer layer(WhiteLabelLayers.Field field, String value) {
        Map<WhiteLabelLayers.Field, String> map = new EnumMap<>(WhiteLabelLayers.Field.class);
        map.put(field, value);
        return WhiteLabelLayers.Layer.of(map);
    }

    @Test
    void merchantLogoOnlyKeepsSpThemeColor() {
        // 核心用例：商户只改 Logo，主题色仍是服务商的，不回落平台默认
        WhiteLabelLayers.Stack stack = new WhiteLabelLayers.Stack(
                layer(WhiteLabelLayers.Field.THEME_COLOR, "#000000"),
                layer(WhiteLabelLayers.Field.THEME_COLOR, "#123456"),
                layer(WhiteLabelLayers.Field.LOGO, "https://mch/logo.png"));

        assertThat(WhiteLabelLayers.resolve(stack, WhiteLabelLayers.Field.LOGO))
                .isEqualTo("https://mch/logo.png");
        assertThat(WhiteLabelLayers.resolve(stack, WhiteLabelLayers.Field.THEME_COLOR))
                .isEqualTo("#123456");
    }

    @Test
    void merchantOverridesThemeColorWhenSet() {
        WhiteLabelLayers.Stack stack = new WhiteLabelLayers.Stack(
                layer(WhiteLabelLayers.Field.THEME_COLOR, "#000000"),
                layer(WhiteLabelLayers.Field.THEME_COLOR, "#123456"),
                layer(WhiteLabelLayers.Field.THEME_COLOR, "#ABCDEF"));

        assertThat(WhiteLabelLayers.resolve(stack, WhiteLabelLayers.Field.THEME_COLOR))
                .isEqualTo("#ABCDEF");
    }

    @Test
    void fallsBackToPlatformWhenUpperLayersEmpty() {
        WhiteLabelLayers.Stack stack = new WhiteLabelLayers.Stack(
                layer(WhiteLabelLayers.Field.SERVICE_PHONE, "400-000-0000"),
                WhiteLabelLayers.Layer.empty(), WhiteLabelLayers.Layer.empty());

        assertThat(WhiteLabelLayers.resolve(stack, WhiteLabelLayers.Field.SERVICE_PHONE))
                .isEqualTo("400-000-0000");
    }

    @Test
    void absentEverywhereReturnsNull() {
        WhiteLabelLayers.Stack stack = new WhiteLabelLayers.Stack(
                WhiteLabelLayers.Layer.empty(), WhiteLabelLayers.Layer.empty(),
                WhiteLabelLayers.Layer.empty());

        assertThat(WhiteLabelLayers.resolve(stack, WhiteLabelLayers.Field.RECEIPT_TITLE)).isNull();
    }

    @Test
    void blankValueCountsAsUnset() {
        // 空字符串不能把继承链断掉（常见坑：把 "" 当成"已配置"）
        WhiteLabelLayers.Stack stack = new WhiteLabelLayers.Stack(
                layer(WhiteLabelLayers.Field.LOGO, "https://platform/logo.png"),
                layer(WhiteLabelLayers.Field.LOGO, "   "),
                WhiteLabelLayers.Layer.empty());

        assertThat(WhiteLabelLayers.resolve(stack, WhiteLabelLayers.Field.LOGO))
                .isEqualTo("https://platform/logo.png");
    }

    @Test
    void resolutionIsPerFieldNotPerLayer() {
        // 商户层只有 Logo，服务商层只有主题色 → 两个字段各自继承到不同层
        WhiteLabelLayers.Stack stack = new WhiteLabelLayers.Stack(
                WhiteLabelLayers.Layer.empty(),
                layer(WhiteLabelLayers.Field.THEME_COLOR, "#123456"),
                layer(WhiteLabelLayers.Field.LOGO, "https://mch/logo.png"));

        Map<WhiteLabelLayers.Field, WhiteLabelLayers.Resolved> resolved =
                WhiteLabelLayers.resolveAll(stack);

        assertThat(resolved.get(WhiteLabelLayers.Field.LOGO).source())
                .isEqualTo(WhiteLabelLayers.Level.MCH);
        assertThat(resolved.get(WhiteLabelLayers.Field.THEME_COLOR).source())
                .isEqualTo(WhiteLabelLayers.Level.SP);
    }

    @Test
    void resolveWithSourceReportsOrigin() {
        WhiteLabelLayers.Resolved resolved = WhiteLabelLayers.resolveWithSource(
                new WhiteLabelLayers.Stack(
                        layer(WhiteLabelLayers.Field.SERVICE_PHONE, "400-1"),
                        WhiteLabelLayers.Layer.empty(), WhiteLabelLayers.Layer.empty()),
                WhiteLabelLayers.Field.SERVICE_PHONE);

        assertThat(resolved.source()).isEqualTo(WhiteLabelLayers.Level.PLATFORM);
    }

    @Test
    void receiptTitleOnlyWritableAtMerchant() {
        assertThat(WhiteLabelLayers.writableAt(WhiteLabelLayers.Level.MCH,
                WhiteLabelLayers.Field.RECEIPT_TITLE)).isTrue();
        assertThat(WhiteLabelLayers.writableAt(WhiteLabelLayers.Level.SP,
                WhiteLabelLayers.Field.RECEIPT_TITLE)).isFalse();
        assertThat(WhiteLabelLayers.writableAt(WhiteLabelLayers.Level.PLATFORM,
                WhiteLabelLayers.Field.RECEIPT_TITLE)).isFalse();
    }

    @Test
    void storeNameOnlyWritableAtMerchant() {
        assertThat(WhiteLabelLayers.writableAt(WhiteLabelLayers.Level.MCH,
                WhiteLabelLayers.Field.STORE_NAME)).isTrue();
        assertThat(WhiteLabelLayers.writableAt(WhiteLabelLayers.Level.SP,
                WhiteLabelLayers.Field.STORE_NAME)).isFalse();
    }

    @Test
    void logoWritableAtEveryLevel() {
        for (WhiteLabelLayers.Level level : WhiteLabelLayers.Level.values()) {
            assertThat(WhiteLabelLayers.writableAt(level, WhiteLabelLayers.Field.LOGO)).isTrue();
        }
    }

    @Test
    void outOfScopeWriteIsRejected() {
        assertThatThrownBy(() -> WhiteLabelLayers.assertWritable(
                WhiteLabelLayers.Level.SP, WhiteLabelLayers.Field.RECEIPT_TITLE))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("不可配置");
    }

    @Test
    void complianceFieldAlwaysRejected() {
        // 第 565 行：合规文案任何层级不可覆盖
        assertThatThrownBy(() -> WhiteLabelLayers.assertNotComplianceField("complianceText"))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("不可覆盖");
        assertThatThrownBy(() -> WhiteLabelLayers.assertNotComplianceField("合规声明"))
                .isInstanceOf(BizException.class);
        assertThatThrownBy(() -> WhiteLabelLayers.assertNotComplianceField("风险提示文案"))
                .isInstanceOf(BizException.class);
    }

    @Test
    void ordinaryFieldPassesComplianceGuard() {
        WhiteLabelLayers.assertNotComplianceField("logoUrl");
        WhiteLabelLayers.assertNotComplianceField(null);
    }

    @Test
    void whiteLabelDoesNotAffectDataOwnership() {
        assertThat(WhiteLabelLayers.affectsDataOwnership()).isFalse();
    }

    @Test
    void domainConfigHiddenWhenWhiteLabelDisabled() {
        assertThat(WhiteLabelLayers.domainConfigVisible(false)).isFalse();
        assertThat(WhiteLabelLayers.domainConfigVisible(true)).isTrue();
    }

    @Test
    void tenantPickerIsForbidden() {
        // 第 565 行：登录页"选择服务商"下拉本身就是一份客户名单
        assertThatThrownBy(() -> WhiteLabelLayers.assertNoTenantPicker(true))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("选择服务商");
        WhiteLabelLayers.assertNoTenantPicker(false);
    }

    @Test
    void themeColorNormalized() {
        assertThat(WhiteLabelLayers.normalizeThemeColor("#a1b2c3")).contains("#A1B2C3");
        assertThat(WhiteLabelLayers.normalizeThemeColor(" ")).isEmpty();
        assertThat(WhiteLabelLayers.normalizeThemeColor(null)).isEmpty();
    }

    @Test
    void themeColorFormatRejected() {
        assertThatThrownBy(() -> WhiteLabelLayers.normalizeThemeColor("red"))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("#RRGGBB");
        assertThatThrownBy(() -> WhiteLabelLayers.normalizeThemeColor("#12345"))
                .isInstanceOf(BizException.class);
    }

    @Test
    void layerOfSkipsBlank() {
        WhiteLabelLayers.Layer layer = WhiteLabelLayers.layerOf(f -> switch (f) {
            case LOGO -> "https://x/logo.png";
            case THEME_COLOR -> " ";
            default -> null;
        });

        assertThat(layer.get(WhiteLabelLayers.Field.LOGO)).isEqualTo("https://x/logo.png");
        assertThat(layer.get(WhiteLabelLayers.Field.THEME_COLOR)).isNull();
    }
}
