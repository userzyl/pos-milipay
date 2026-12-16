package com.pay.milipay.govern.domain.branding;

import com.pay.milipay.common.error.BizException;
import com.pay.milipay.common.error.CommonErrorCode;
import java.util.List;

/**
 * §3.10（第 567 行）域名绑定的两条固化规则。
 *
 * <p>原文：<b>渠道回调永不用租户域</b>，否则租户一换绑，在途订单全部悬空；
 * <b>域名不参与数据归属</b>，归属只由登录令牌决定。</p>
 *
 * <p>四步校验：归属证明 → 解析指向 → 证书签发 → 人工审核，<b>缺一不可</b>。
 * 把四步拆成枚举而不是一个 {@code verified} 布尔量，是因为"少哪一步"决定
 * 用户该做什么，只给 true/false 会让支持工单无法定位。</p>
 */
public final class DomainBindingRules {

    /** 域名类型。 */
    public enum DomainType {
        /** 租户子域（与租户一对一）。 */
        SUB,
        /** 租户自有域（需四步校验）。 */
        CUSTOM,
        /** 渠道回调域（只允许平台主域）。 */
        CALLBACK
    }

    /** 四步校验。 */
    public enum VerifyStep {
        /** 未开始。 */
        NONE,
        /** ① 归属证明。 */
        OWNERSHIP,
        /** ② 解析指向。 */
        DNS,
        /** ③ 证书签发。 */
        CERT,
        /** ④ 人工审核。 */
        REVIEW
    }

    private static final List<VerifyStep> ORDERED =
            List.of(VerifyStep.OWNERSHIP, VerifyStep.DNS, VerifyStep.CERT, VerifyStep.REVIEW);

    private DomainBindingRules() {
    }

    /** 四步顺序（用于提示"还差哪一步"）。 */
    public static List<VerifyStep> steps() {
        return ORDERED;
    }

    /**
     * 渠道回调永不用租户域（第 567 行）。
     *
     * @param domainType 域名类型
     * @param isPlatformPrimaryDomain 是否平台主域
     * @throws BizException 试图把租户域用于渠道回调
     */
    public static void assertCallbackUsesPlatformDomain(DomainType domainType,
                                                        boolean isPlatformPrimaryDomain) {
        if (domainType == DomainType.CALLBACK && !isPlatformPrimaryDomain) {
            // 租户换绑会让在途订单的回调地址失效，订单全部悬空
            throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION,
                    "渠道回调地址必须使用平台主域，永不用租户域（§3.10 第 567 行）");
        }
    }

    /**
     * 域名不参与数据归属（第 567 行）：归属只由登录令牌决定。
     *
     * <p>本方法只表达口径，防止有人拿 Host 头去推断租户。</p>
     */
    public static boolean domainDeterminesTenant() {
        return false;
    }

    /** 下一步该做什么；四步全完成返回 {@code null}。 */
    public static VerifyStep nextStep(VerifyStep done) {
        if (done == null || done == VerifyStep.NONE) {
            return VerifyStep.OWNERSHIP;
        }
        int index = ORDERED.indexOf(done);
        if (index < 0 || index + 1 >= ORDERED.size()) {
            return null;
        }
        return ORDERED.get(index + 1);
    }

    /** 是否四步全部完成。 */
    public static boolean fullyVerified(VerifyStep done) {
        return done == VerifyStep.REVIEW;
    }

    /**
     * 跳步校验：必须先归属证明再验 DNS，先验 DNS 再签证书，最后人工审核。
     *
     * @throws BizException 跳步
     */
    public static void assertStepInOrder(VerifyStep done, VerifyStep advancingTo) {
        VerifyStep expected = nextStep(done);
        if (expected == null) {
            throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION,
                    "域名已完成四步校验，无需继续推进");
        }
        if (advancingTo != expected) {
            throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION,
                    "域名校验必须按 " + ORDERED + " 顺序，当前应做 " + expected
                            + "，实际推进到 " + advancingTo);
        }
    }

    /**
     * 自有域未四步完成时不得启用（第 567 行"缺一不可"）。
     *
     * @throws BizException 未完成
     */
    public static void assertUsable(VerifyStep done, String domainType) {
        if (!"SUB".equals(domainType) && !fullyVerified(done)) {
            throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION,
                    "自有域四步校验未全部完成（当前 " + done + "），不得启用（§3.10 第 567 行）");
        }
    }

    /** 域名格式最小校验：拒绝协议头、端口与通配符。 */
    public static void assertDomainFormat(String domain) {
        if (domain == null || domain.isBlank()) {
            throw new BizException(CommonErrorCode.PARAM_MISSING, "域名必填");
        }
        String trimmed = domain.trim();
        if (trimmed.contains("://") || trimmed.contains("/") || trimmed.contains(":")
                || trimmed.contains("*")) {
            throw new BizException(CommonErrorCode.PARAM_MISSING,
                    "域名只填主机名，不含协议头、端口、路径或通配符: " + domain);
        }
        if (!trimmed.matches("^[a-zA-Z0-9]([a-zA-Z0-9-]*[a-zA-Z0-9])?(\\.[a-zA-Z0-9]([a-zA-Z0-9-]*[a-zA-Z0-9])?)+$")) {
            throw new BizException(CommonErrorCode.PARAM_MISSING, "域名格式非法: " + domain);
        }
    }
}
