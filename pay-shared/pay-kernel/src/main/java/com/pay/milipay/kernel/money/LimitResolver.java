package com.pay.milipay.kernel.money;

/**
 * 限额取严：监管 L1 / 渠道 L2 / 平台 L3 / 商户 L4 取最小值。
 *
 * <p>0 或 null 表示该层未配置，忽略而不是当成 0 元限额；四层都未配置时
 * {@code configured=false}，调用方必须拒绝而不是放行。</p>
 */
public final class LimitResolver {

    public record LimitLayer(String name, Long amountFen) {
        public LimitLayer {
            if (amountFen != null && amountFen < 0) {
                throw new IllegalArgumentException("limit must not be negative");
            }
        }
    }

    public record LimitResolution(Long effectiveFen, String effectiveLayer, boolean configured,
                                  boolean merchantExceedsPlatform) {
    }

    private LimitResolver() {
    }

    /**
     * 四层限额取最小值；0/null 视为"该层未配置"而不是 0 元限额。
     * 四层都没配置时返回 configured=false，调用方必须拒绝，不能默认放行。
     */
    public static LimitResolution resolve(LimitLayer regulatory, LimitLayer channel,
                                          LimitLayer platform, LimitLayer merchant) {
        LimitLayer[] layers = {regulatory, channel, platform, merchant};
        Long effective = null;
        String effectiveLayer = null;
        boolean merchantExceedsPlatform = false;
        if (platform != null && platform.amountFen() != null && platform.amountFen() > 0
                && merchant != null && merchant.amountFen() != null
                && merchant.amountFen() > platform.amountFen()) {
            merchantExceedsPlatform = true;
        }
        for (LimitLayer layer : layers) {
            if (layer == null || layer.amountFen() == null || layer.amountFen() == 0) {
                continue;
            }
            if (effective == null || layer.amountFen() < effective) {
                effective = layer.amountFen();
                effectiveLayer = layer.name();
            }
        }
        return new LimitResolution(effective, effectiveLayer, effective != null, merchantExceedsPlatform);
    }
}
