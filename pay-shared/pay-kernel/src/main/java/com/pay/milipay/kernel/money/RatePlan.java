package com.pay.milipay.kernel.money;

/**
 * 费率恒等式：商户费率 = 通道成本 + 服务商分润 + 平台留存（单位 bp）。
 *
 * <p>平台留存是推导值，不参与配置；任何组合不成立即拒绝生效。</p>
 */
public record RatePlan(int merchantRateBp, int channelCostBp, int serviceProviderBp, int platformBp) {

    public static RatePlan of(int merchantRateBp, int channelCostBp, int serviceProviderBp) {
        if (merchantRateBp <= 0 || channelCostBp < 0 || serviceProviderBp < 0) {
            throw new IllegalArgumentException("rate values are invalid");
        }
        if (channelCostBp + serviceProviderBp > merchantRateBp) {
            throw new IllegalArgumentException("cost plus profit exceeds merchant rate");
        }
        return new RatePlan(merchantRateBp, channelCostBp, serviceProviderBp,
                merchantRateBp - channelCostBp - serviceProviderBp);
    }

    public boolean balanced() {
        return merchantRateBp == channelCostBp + serviceProviderBp + platformBp;
    }

    public RatePlan requireBalanced() {
        if (!balanced()) {
            throw new IllegalStateException("rate identity is broken");
        }
        return this;
    }
}
