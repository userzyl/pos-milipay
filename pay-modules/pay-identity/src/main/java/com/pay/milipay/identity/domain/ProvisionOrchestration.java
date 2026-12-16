package com.pay.milipay.identity.domain;

import com.pay.milipay.common.error.BizException;
import com.pay.milipay.common.error.CommonErrorCode;
import java.util.List;

/**
 * §3.11.6（第 637–643 行）开通即初始化：五步，任一步失败整体回滚。
 *
 * <p>文档要求"必须同事务完成"，但实测库分布是：
 * {@code account}/{@code sys_user}/{@code role}/{@code user_role} 在 <b>platform</b>；
 * {@code sp_profile}/{@code mch_profile}/{@code direct_profile}/{@code tenant_lifecycle} 在 <b>tenant</b>。
 * 本地事务跨不了两个库，所以<b>不能假装原子</b>。</p>
 *
 * <p>本类定义"编排 + 补偿"的口径：
 * <ol>
 *   <li>五步顺序固定，前一步未完成不得进下一步；</li>
 *   <li>任一步失败 → 主体置 {@code PROVISIONING}（可观测中间态，不放行登录），
 *       写 {@code provision_retry} 待重试；</li>
 *   <li>重试按 {@code business_key} 幂等，不产生"半个租户"。</li>
 * </ol>
 * 这样做的可验证性比"先建主体后补账号"强：后者静默留下空壳，没人知道少了什么。</p>
 */
public final class ProvisionOrchestration {

    /** 五步（§3.11.6 第 641 行）。 */
    public enum Step {
        /** ① 建主体（tenant 库）。 */
        OWNER,
        /** ② 建管理员账号（platform 库）。 */
        ACCOUNT,
        /** ③ 授管理员角色（platform 库）。 */
        ROLE,
        /** ④ 绑数据域（platform 库）。 */
        SCOPE,
        /** ⑤ 生成首登改密令牌（platform 库）。 */
        TOKEN
    }

    /** 开通场景。 */
    public enum Scene {
        TENANT_OPEN("租户开通", Step.TOKEN),
        SP_OPEN("服务商开通", Step.TOKEN),
        MCH_APPLY("商户进件通过", Step.TOKEN),
        DIRECT_OPEN("直连商户开通", Step.SCOPE);

        private final String label;
        private final Step lastStep;

        Scene(String label, Step lastStep) {
            this.label = label;
            this.lastStep = lastStep;
        }

        public String label() {
            return label;
        }

        /** 该场景的必达步骤（直连只到绑数据域，第 643 行没有"首登令牌"一步）。 */
        public Step lastStep() {
            return lastStep;
        }
    }

    private ProvisionOrchestration() {
    }

    /** 幂等键：场景:主体类型:主体编号（与 V58 的 {@code business_key} 口径一致）。 */
    public static String businessKey(Scene scene, String ownerType, String ownerNo) {
        if (scene == null || ownerType == null || ownerNo == null) {
            throw new BizException(CommonErrorCode.PARAM_MISSING, "开通幂等键参数缺失");
        }
        return scene.name() + ":" + ownerType + ":" + ownerNo;
    }

    /** 下一步；已完成最后一步时返回 {@code null}。 */
    public static Step next(Scene scene, Step reached) {
        if (reached == null) {
            return Step.OWNER;
        }
        Step[] all = Step.values();
        for (int i = 0; i < all.length; i++) {
            if (all[i] == reached) {
                if (i + 1 >= all.length) {
                    return null;
                }
                Step candidate = all[i + 1];
                return candidate.ordinal() > scene.lastStep().ordinal() ? null : candidate;
            }
        }
        return Step.OWNER;
    }

    /** 是否已到该场景的终态。 */
    public static boolean completed(Scene scene, Step reached) {
        return reached != null && reached.ordinal() >= scene.lastStep().ordinal();
    }

    /**
     * 步骤顺序断言：不允许跳步（例如先绑数据域再建账号）。
     *
     * @throws BizException 跳步
     */
    public static void assertInOrder(Scene scene, Step expected, Step actual) {
        if (actual == null) {
            throw new BizException(CommonErrorCode.PARAM_MISSING, "开通步骤缺失");
        }
        if (actual.ordinal() > expected.ordinal()) {
            throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION,
                    "开通步骤必须按 " + List.of(Step.values()) + " 顺序执行，当前期望 "
                            + expected + " 实际 " + actual);
        }
    }

    /**
     * 失败后的主体状态：必须是可观测中间态，不能直接 ACTIVE，
     * 也不能回滚成"不存在"（回滚不掉租户库已有数据，谎报成功更糟）。
     */
    public static String ownerStatusOnFailure() {
        return "PROVISIONING";
    }

    /** 成功后的主体状态。 */
    public static String ownerStatusOnSuccess() {
        return "ACTIVE";
    }

    /** 是否允许该主体登录（PROVISIONING 不放行，第 653 行验收要点 7）。 */
    public static boolean loginAllowed(String ownerStatus) {
        return ownerStatusOnSuccess().equals(ownerStatus);
    }

    /** 重试退避：1/2/4/8/16/30 分钟封顶。 */
    public static long retryDelayMinutes(int retryCount) {
        int capped = Math.min(Math.max(retryCount, 0), 5);
        return Math.min(30L, 1L << capped);
    }

    /**
     * "主体必有管理员"（第 584 行）：主体存在而管理员为空即数据缺陷。
     *
     * @throws BizException 主体已 ACTIVE 但没有管理员
     */
    public static void assertAdminPresent(String ownerStatus, long adminCount) {
        if (ownerStatusOnSuccess().equals(ownerStatus) && adminCount <= 0) {
            throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION,
                    "主体已开通但管理员为空，属数据缺陷（§3.11.1）；应回到 PROVISIONING 重试");
        }
    }
}
