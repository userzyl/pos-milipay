package com.pay.milipay.identity.domain;

import com.pay.milipay.common.error.BizException;
import com.pay.milipay.common.error.CommonErrorCode;

/**
 * §3.11.5（第 631 行）MFA 策略：平台岗强制 TOTP；服务商/商户管理员可开启；
 * 开启后找回密码仍需 MFA。
 *
 * <p>"可开启"与"必须开启"必须分开：把服务商管理员也强制 MFA 会让现有租户登录不上，
 * 属于把可选做成强制；反过来平台岗不强制则超管账号只靠密码。</p>
 */
public final class MfaPolicy {

    /** 账号域。 */
    public enum Domain {
        /** 平台岗：强制 TOTP。 */
        PLATFORM,
        /** 服务商管理员：可选。 */
        SERVICE_PROVIDER,
        /** 商户管理员：可选。 */
        MERCHANT,
        /** 直连商户：可选。 */
        DIRECT_MERCHANT
    }

    private MfaPolicy() {
    }

    /** 是否强制开启 MFA（只有平台岗）。 */
    public static boolean mandatory(Domain domain) {
        return domain == Domain.PLATFORM;
    }

    /** owner_type → 账号域；未知按商户域（最宽松，不误伤）。 */
    public static Domain domainOf(String ownerType) {
        if ("PLATFORM".equalsIgnoreCase(ownerType)) {
            return Domain.PLATFORM;
        }
        if ("SP".equalsIgnoreCase(ownerType)) {
            return Domain.SERVICE_PROVIDER;
        }
        if ("DIRECT".equalsIgnoreCase(ownerType)) {
            return Domain.DIRECT_MERCHANT;
        }
        return Domain.MERCHANT;
    }

    /** 是否允许开启 MFA（除平台岗外都允许，由本人主动开启）。 */
    public static boolean optional(Domain domain) {
        return domain != Domain.PLATFORM;
    }

    /**
     * 登录前的 MFA 前置校验。
     *
     * @param domain     账号域
     * @param mfaEnabled 是否已开启
     * @param hasSecret  是否已绑定 TOTP 密钥
     * @throws BizException 平台岗未绑定密钥
     */
    public static void assertLoginAllowed(Domain domain, boolean mfaEnabled, boolean hasSecret) {
        if (mandatory(domain) && (!mfaEnabled || !hasSecret)) {
            throw new BizException(CommonErrorCode.NO_PERMISSION,
                    "平台岗必须绑定并开启 TOTP 后才能登录（§3.11.5）");
        }
    }

    /**
     * 校验 TOTP 动态码。
     *
     * <p>本项目不引入 TOTP 依赖库（§2.8 不新增无必要依赖），这里只做格式与
     * "是否已开启"的前置判断；真正的 HMAC 校验由接入方在边界实现并回传结果。</p>
     *
     * @param code            用户输入的 6 位码
     * @param verifiedByCodec 由编解码器校验后的结果
     */
    public static void assertCodeAccepted(String code, boolean verifiedByCodec) {
        if (code == null || !code.matches("\\d{6}")) {
            throw new BizException(CommonErrorCode.PARAM_MISSING, "动态码必须是 6 位数字");
        }
        if (!verifiedByCodec) {
            throw new BizException(CommonErrorCode.NO_PERMISSION, "动态码错误或已失效");
        }
    }

    /**
     * 找回密码时的 MFA 前置（第 631 行"开启后找回密码仍需 MFA"）。
     *
     * @throws BizException 已开启 MFA 但本次未通过 MFA
     */
    public static void assertRecoveryAllowed(boolean mfaEnabled, boolean mfaPassed) {
        if (mfaEnabled && !mfaPassed) {
            throw new BizException(CommonErrorCode.NO_PERMISSION,
                    "该账号已开启 MFA，找回密码仍需通过 MFA 校验（§3.11.5）");
        }
    }
}
