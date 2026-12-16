package com.pay.milipay.merchant.domain;

import com.pay.milipay.common.error.BizException;
import com.pay.milipay.common.error.CommonErrorCode;

/**
 * 费率恒等式校验（§1.2 硬规则 1、§5.7.3 第 2 步）。
 *
 * <p>恒等式：{@code 商户费率 = 通道成本 + 服务商分润 + 平台留存}（单位都是 bp）。
 * 不成立直接拒绝保存，不允许"先存后算"——配置侧的算术错误在交易侧
 * 会变成"每笔都亏"，且事后无法从历史订单反推是哪次配置错了。</p>
 *
 * <p>三条拒绝条件：
 * <ol>
 *   <li>恒等式不成立（差的不是 0）；</li>
 *   <li>商户费率低于可用号源最低成本（平台亏钱）；</li>
 *   <li>商户费率高于合同上限（向商户乱收费）。</li>
 * </ol></p>
 */
public final class RateIdentityValidator {

    private RateIdentityValidator() {
    }

    /** 校验入参：全部为 bp 整数。 */
    public record Check(int merchantRateBp, int costBp, int spProfitBp, int platformRetainBp,
                        Integer contractCapBp) {
    }

    /** 校验结果：通过时返回 null，不通过时返回中文原因（可直接展示给运营）。 */
    public record Violation(String code, String message) {

        public boolean isPresent() {
            return code != null;
        }
    }

    /**
     * 校验一次调价。
     *
     * @param check 入参
     * @return 违规原因；null 表示通过
     */
    public static Violation check(Check check) {
        if (check == null) {
            return new Violation("PARAM_MISSING", "校验参数不能为空");
        }
        if (check.merchantRateBp() < 0 || check.costBp() < 0
                || check.spProfitBp() < 0 || check.platformRetainBp() < 0) {
            return new Violation("NEGATIVE_RATE", "费率与分润不能为负");
        }
        if (check.merchantRateBp() < check.costBp()) {
            return new Violation("BELOW_COST",
                    "商户费率低于可用号源最低成本 " + bpToPercent(check.costBp()));
        }
        if (check.contractCapBp() != null && check.merchantRateBp() > check.contractCapBp()) {
            return new Violation("ABOVE_CONTRACT",
                    "商户费率高于合同上限 " + bpToPercent(check.contractCapBp()));
        }
        int sum = check.costBp() + check.spProfitBp() + check.platformRetainBp();
        if (sum != check.merchantRateBp()) {
            return new Violation("IDENTITY_BROKEN",
                    "费率恒等式不成立：商户 " + bpToPercent(check.merchantRateBp())
                            + " ≠ 成本 " + bpToPercent(check.costBp())
                            + " + 分润 " + bpToPercent(check.spProfitBp())
                            + " + 平台留存 " + bpToPercent(check.platformRetainBp()));
        }
        return null;
    }

    /** 不通过即抛异常；供服务层在保存前调用。 */
    public static void require(Check check) {
        Violation violation = check(check);
        if (violation != null) {
            if ("BELOW_COST".equals(violation.code()) || "ABOVE_CONTRACT".equals(violation.code())) {
                throw new BizException(CommonErrorCode.PARAM_MISSING, violation.message());
            }
            throw new BizException(CommonErrorCode.AMOUNT_INVALID, violation.message());
        }
    }

    /** bp → 百分数展示（30 bp = 0.30%）。 */
    public static String bpToPercent(int bp) {
        return String.format("%.2f%%", bp / 100.0);
    }

    /**
     * 服务商自助调价边界（§5.7.5）。
     *
     * <p>越界<b>直接拒绝，不静默截断</b>——截断会让服务商误以为按自己填的值生效。
     * 另外校验步长：必须是 stepBp 的整数倍，避免出现 0.375% 这类无法对账的费率。</p>
     *
     * @param requestedBp 服务商提交的费率
     * @param floorBp     下限（最低成本 + 平台最低留存）
     * @param capBp       上限（合同最高费率）
     * @param stepBp      最小步长，默认 1
     * @return 违规原因；null 表示通过
     */
    public static Violation checkSelfService(int requestedBp, int floorBp, int capBp, int stepBp) {
        if (requestedBp < floorBp) {
            return new Violation("BELOW_FLOOR",
                    "低于最低可设费率 " + bpToPercent(floorBp) + "，请联系平台商务");
        }
        if (requestedBp > capBp) {
            return new Violation("ABOVE_CAP",
                    "高于合同最高费率 " + bpToPercent(capBp) + "，请联系平台商务");
        }
        if (stepBp > 0 && requestedBp % stepBp != 0) {
            return new Violation("STEP_INVALID", "费率必须是 " + stepBp + "bp 的整数倍");
        }
        return null;
    }
}
