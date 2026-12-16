package com.pay.milipay.route.domain.allocation;

import com.pay.milipay.common.error.BizException;
import com.pay.milipay.common.error.CommonErrorCode;
import java.util.List;

/**
 * §4.10.4（第 1081–1094 行）号源分配规则。
 *
 * <p>核心口径：<b>分配是授权关系，不是字段拷贝</b>（第 1083 行）——所以改归属不是改一个字段，
 * 而是"走迁移/换绑流程"，必须显式拒绝直接改 {@code owner_tenant_id}。</p>
 *
 * <p>机动池（第 1090 行）不是财务保守：号源额度是渠道给的硬顶，全部分给商户后，
 * 新商户进件、临时提额、故障迁移都没有余量，只能停业务。所以出厂留 10%。</p>
 *
 * <p>S12 零调用清理：§4.10.4 第 1092 行的"视图 ↔ 路由决策日志对账（差异 &gt; 1% 告警）"
 * 三个纯函数（diffExceedsThreshold/diffRatioBp/crossDatabaseReconcileStatus）全仓
 * 无主代码调用方，已删除；跨库实时比对落地时（需租户侧定时任务上报聚合数）再重建。</p>
 */
public final class SourceAllocationRules {

    /** 机动比例出厂默认：10% = 1000 基点（第 1090 行）。 */
    public static final int DEFAULT_RESERVE_RATIO_BP = 1000;
    /** 基点总数。 */
    public static final int BP_DIVISOR = 10000;

    private SourceAllocationRules() {
    }

    /**
     * 可分配额上限 = 号源总额度 ×（1 − 机动比例）。
     *
     * @param totalQuotaFen  号源总额度（分）
     * @param reserveRatioBp 机动比例基点；非法时按出厂 10% 处理
     * @return 可分配给商户的总额度（分）
     */
    public static long allocatableFen(long totalQuotaFen, Integer reserveRatioBp) {
        if (totalQuotaFen <= 0) {
            return 0L;
        }
        int ratio = validRatioBp(reserveRatioBp);
        // long 乘法避免大额度溢出；向下取整 → 机动池只多不少（宁可多留余量）
        return totalQuotaFen * (BP_DIVISOR - ratio) / BP_DIVISOR;
    }

    /** 机动比例合法性：0–10000。非法值一律按出厂 10%，不静默放行 0%（0% = 不留机动）。 */
    public static int validRatioBp(Integer reserveRatioBp) {
        if (reserveRatioBp == null || reserveRatioBp < 0 || reserveRatioBp > BP_DIVISOR) {
            return DEFAULT_RESERVE_RATIO_BP;
        }
        return reserveRatioBp;
    }

    /** 超额判定所需的三数值（第 1090 行"展示已分配/可分配/本次申请"）。 */
    public record QuotaCheck(long allocatedFen, long allocatableFen, long requestedFen) {

        /** 本次分配后的累计额度。 */
        public long afterGrantFen() {
            return allocatedFen + requestedFen;
        }

        public boolean exceeded() {
            return afterGrantFen() > allocatableFen;
        }

        /** 拒绝时报的三数值文案（第 1090 行要求必须展示）。 */
        public String message() {
            return "额度超额：已分配 " + allocatedFen + " 分，可分配 " + allocatableFen
                    + " 分，本次申请 " + requestedFen + " 分（§4.10.4）";
        }
    }

    /**
     * 额度校验（第 1090 行）。
     *
     * @throws BizException 超额
     */
    public static QuotaCheck assertQuota(long alreadyAllocatedFen, long totalQuotaFen,
                                          Integer reserveRatioBp, long requestedFen) {
        if (requestedFen <= 0) {
            throw new BizException(CommonErrorCode.AMOUNT_INVALID, "本次申请额度必须大于 0");
        }
        long allocatable = allocatableFen(totalQuotaFen, reserveRatioBp);
        QuotaCheck check = new QuotaCheck(alreadyAllocatedFen, allocatable, requestedFen);
        if (check.exceeded()) {
            throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION, check.message());
        }
        return check;
    }

    /**
     * 第 1087 行：不允许直接改号源归属服务商。
     *
     * @throws BizException 无条件拒绝，指引走迁移流程
     */
    public static void assertOwnerChangeNotDirect(String currentOwnerNo, String newOwnerNo) {
        if (newOwnerNo != null && !newOwnerNo.equals(currentOwnerNo)) {
            throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION,
                    "号源归属变更不允许直接修改，请走迁移/换绑流程（§4.8、§4.10.4 第 1087 行）");
        }
    }

    /**
     * 第 1089 行：应用 ↔ 号源 ↔ 商户三方必须一致。
     *
     * @throws BizException 不一致，并指出具体是哪两项
     */
    public static void assertTripleConsistent(String appSourceNo, String targetSourceNo,
                                              String appMchNo, String targetMchNo,
                                              boolean appidBoundToSubMchid) {
        if (appSourceNo != null && targetSourceNo != null && !appSourceNo.equals(targetSourceNo)) {
            throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION,
                    "应用绑定的号源（" + appSourceNo + "）与目标号源（" + targetSourceNo
                            + "）不一致（§4.10.4 第 1089 行）");
        }
        if (appMchNo != null && targetMchNo != null && !appMchNo.equals(targetMchNo)) {
            throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION,
                    "应用绑定的商户（" + appMchNo + "）与目标商户（" + targetMchNo
                            + "）不一致（§4.10.4 第 1089 行）");
        }
        if (!appidBoundToSubMchid) {
            throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION,
                    "sub_appid 与 sub_mchid 无绑定关系，三方不一致（§4.10.4 第 1089 行）");
        }
    }

    /**
     * 第 1091 行：回收前查在途与未结退款；有在途拒绝并给出笔数与金额。
     *
     * @param inflightCount     在途笔数
     * @param inflightAmountFen 在途金额（分）
     * @throws BizException 有在途
     */
    public static void assertRevocable(long inflightCount, long inflightAmountFen) {
        if (inflightCount > 0) {
            throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION,
                    "存在在途交易，拒绝回收额度：在途 " + inflightCount + " 笔，金额 "
                            + inflightAmountFen + " 分（§4.10.4 第 1091 行）");
        }
    }

    /** 一商户可绑多号源（第 1088 行），所以不做"一商户只能有一个分配"的限制。 */
    public static void assertMultipleBindingsAllowed(List<String> existingSourceNos,
                                                     String newSourceNo) {
        // 需求明确允许多绑，这里只防重复绑定同一号源同场景（DB 唯一键也会拦）
        if (existingSourceNos != null && existingSourceNos.contains(newSourceNo)) {
            throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION,
                    "该商户已绑定此号源的相同场景，请勿重复分配（§4.10.4 第 1088 行）");
        }
    }
}
