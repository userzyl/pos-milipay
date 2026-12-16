package com.pay.milipay.govern.domain.branding;

import com.pay.milipay.common.error.BizException;
import com.pay.milipay.common.error.CommonErrorCode;
import java.util.EnumMap;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;

/**
 * §3.10（第 555–569 行）白标三级<b>逐字段继承</b>。
 *
 * <p>原文：取值顺序唯一，三级 → 二级 → 一级，逐字段继承——商户只改了 Logo，
 * 主题色仍是服务商的，<b>不回落到平台默认</b>。</p>
 *
 * <p>"逐字段"是这条需求的核心：把整层配置整体替换（常见偷懒做法）会让商户
 * 只填 Logo 后主题色、客服电话全部丢失。所以解析必须<b>逐字段</b>从三级往上找，
 * 每个字段独立继承，而不是整层 fallback。</p>
 *
 * <p>合规文案任何层级不可覆盖（第 565 行）：不是"三级都填时取平台值"，
 * 而是<b>结构上不提供这个字段</b>——本类里没有合规相关字段。</p>
 */
public final class WhiteLabelLayers {

    /** 层级。 */
    public enum Level {
        /** 一级：平台默认。 */
        PLATFORM,
        /** 二级：服务商白标。 */
        SP,
        /** 三级：商户品牌。 */
        MCH
    }

    /** 可继承字段。 */
    public enum Field {
        LOGO("logo"),
        THEME_COLOR("主题色"),
        SERVICE_PHONE("客服电话"),
        AGREEMENT_URL("协议链接"),
        STORE_NAME("门店名"),
        RECEIPT_TITLE("小票抬头"),
        CASHIER_LOGO("收银台 Logo");

        private final String label;

        Field(String label) {
            this.label = label;
        }

        public String label() {
            return label;
        }
    }

    /** 某一层的配置；字段为 null 表示该层未配置，需继续向上继承。 */
    public record Layer(Map<Field, String> values) {

        public static Layer empty() {
            return new Layer(Map.of());
        }

        public static Layer of(Map<Field, String> values) {
            return new Layer(values == null ? Map.of() : Map.copyOf(values));
        }

        public String get(Field field) {
            return values.get(field);
        }
    }

    /** 三级完整配置。 */
    public record Stack(Layer platform, Layer sp, Layer mch) {
    }

    /** 生效值 + 来源层级。 */
    public record Resolved(String value, Level source) {
    }

    private WhiteLabelLayers() {
    }

    /**
     * 逐字段解析：三级 → 二级 → 一级，取第一个非空。
     *
     * <p>注意不是"整层取第一个非空层"——那正是要避免的错误实现。</p>
     *
     * @return 该字段最终生效值；三层都没有返回 {@code null}（调用方按"配置缺失"处理）
     */
    public static String resolve(Stack stack, Field field) {
        Resolved resolved = resolveWithSource(stack, field);
        return resolved == null ? null : resolved.value();
    }

    /** 逐字段解析并记录来源层。 */
    public static Resolved resolveWithSource(Stack stack, Field field) {
        if (stack == null || field == null) {
            return null;
        }
        Map<Level, Layer> ordered = new EnumMap<>(Level.class);
        ordered.put(Level.MCH, stack.mch());
        ordered.put(Level.SP, stack.sp());
        ordered.put(Level.PLATFORM, stack.platform());
        for (Level level : new Level[]{Level.MCH, Level.SP, Level.PLATFORM}) {
            Layer layer = ordered.get(level);
            if (layer == null) {
                continue;
            }
            String value = layer.get(field);
            if (value != null && !value.isBlank()) {
                return new Resolved(value, level);
            }
        }
        return null;
    }

    /** 解析全部字段，返回每个字段的生效值与来源层级（便于"为什么显示这个"追溯）。 */
    public static Map<Field, Resolved> resolveAll(Stack stack) {
        Map<Field, Resolved> result = new EnumMap<>(Field.class);
        for (Field field : Field.values()) {
            Resolved resolved = resolveWithSource(stack, field);
            if (resolved != null) {
                result.put(field, resolved);
            }
        }
        return result;
    }

    /**
     * 该层级是否允许配置该字段（第 559–563 行“可覆盖 / 不可覆盖”列表）。
     *
     * <p>例：小票抬头只有三级可配；服务商配它属于越界，应当拒绝保存而不是静默忽略。</p>
     */
    public static boolean writableAt(Level level, Field field) {
        if (level == null || field == null) {
            return false;
        }
        return switch (field) {
            case LOGO, THEME_COLOR, SERVICE_PHONE, AGREEMENT_URL -> true;
            // 门店名 / 小票抬头 / 收银台 Logo 只有三级可配（第 563 行）
            case STORE_NAME, RECEIPT_TITLE, CASHIER_LOGO -> level == Level.MCH;
        };
    }

    /**
     * 保存前校验：越界配置直接拒绝，不静默忽略。
     *
     * @throws BizException 该层级不可配该字段
     */
    public static void assertWritable(Level level, Field field) {
        if (!writableAt(level, field)) {
            throw new BizException(CommonErrorCode.PARAM_MISSING,
                    level + " 层不可配置 " + field.label() + "（§3.10 第 559–563 行）");
        }
    }

    /**
     * 合规文案任何层级不可覆盖（第 565 行）。
     *
     * <p>做法不是"覆盖时取平台值"，而是<b>根本不提供字段</b>；这里作为守卫，
     * 防止后来者顺手加一个 {@code complianceText} 字段。</p>
     *
     * @throws BizException 试图写合规类字段
     */
    public static void assertNotComplianceField(String fieldName) {
        if (fieldName == null) {
            return;
        }
        String lower = fieldName.toLowerCase(java.util.Locale.ROOT);
        if (lower.contains("compliance") || lower.contains("regulatory")
                || fieldName.contains("风险提示") || fieldName.contains("合规")) {
            throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION,
                    "合规声明与风控提示文案任何层级不可覆盖（§3.10 第 565 行）");
        }
    }

    /**
     * 白标 ≠ 独立部署，不影响数据归属与隔离（第 565 行）。
     *
     * <p>提醒实现者：解析出的品牌值只影响展示，不得参与租户判定。</p>
     */
    public static boolean affectsDataOwnership() {
        return false;
    }

    /** 未开通白标的租户不显示自有域配置入口（第 565 行）。 */
    public static boolean domainConfigVisible(boolean whiteLabelEnabled) {
        return whiteLabelEnabled;
    }

    /** 登录页不提供"选择服务商"下拉（第 565 行：那本身就是一份客户名单）。 */
    public static void assertNoTenantPicker(boolean hasTenantPicker) {
        if (hasTenantPicker) {
            throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION,
                    "登录页不得提供“选择服务商”下拉（§3.10 第 565 行）");
        }
    }

    /** 便捷：主题色格式校验（#RRGGBB）。 */
    public static Optional<String> normalizeThemeColor(String raw) {
        if (raw == null || raw.isBlank()) {
            return Optional.empty();
        }
        String trimmed = raw.trim();
        if (!trimmed.matches("^#[0-9a-fA-F]{6}$")) {
            throw new BizException(CommonErrorCode.PARAM_MISSING,
                    "主题色必须是 #RRGGBB 格式: " + raw);
        }
        return Optional.of(trimmed.toUpperCase(java.util.Locale.ROOT));
    }

    /** 从 {@code Function} 组装 Layer 的小工具，避免调用方到处写 Map 构造。 */
    public static Layer layerOf(Function<Field, String> getter) {
        if (getter == null) {
            return Layer.empty();
        }
        Map<Field, String> values = new EnumMap<>(Field.class);
        for (Field field : Field.values()) {
            String value = getter.apply(field);
            if (value != null && !value.isBlank()) {
                values.put(field, value);
            }
        }
        return new Layer(values);
    }
}
