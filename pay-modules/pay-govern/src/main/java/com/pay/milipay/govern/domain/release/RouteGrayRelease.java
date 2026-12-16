package com.pay.milipay.govern.domain.release;

import com.pay.milipay.common.error.BizException;
import com.pay.milipay.common.error.CommonErrorCode;
import java.util.List;

/**
 * §8.4（第 2344 行）灰度放量与一键回退。
 *
 * <p>原文：「灰度按服务商 1% → 10% → 50% → 全量，<b>必须能一键回退</b>——
 * 只有灰度没有回退，等于只减速不刹车。」</p>
 *
 * <p>所以本类的核心不是"能放量"，而是"<b>任何时刻都能退回去</b>"：
 * 升档只能按 1%→10%→50%→全量顺序逐级走（不能跳档），回退可以一步到位。</p>
 */
public final class RouteGrayRelease {

    /** 四档基点：1% / 10% / 50% / 全量。 */
    public static final List<Integer> STAGES_BP = List.of(100, 1000, 5000, 10000);

    /** 灰度状态。 */
    public enum Status {
        /** 草稿（未生效）。 */
        DRAFT,
        /** 运行中。 */
        RUNNING,
        /** 已回退。 */
        ROLLED_BACK,
        /** 已全量完成。 */
        COMPLETED
    }

    private RouteGrayRelease() {
    }

    /** 首档基点（1%）。 */
    public static int firstStageBp() {
        return STAGES_BP.get(0);
    }

    /** 是否合法档位。 */
    public static boolean validStage(int stageBp) {
        return STAGES_BP.contains(stageBp);
    }

    /**
     * 校验档位合法性。
     *
     * @throws BizException 非法档位
     */
    public static void assertValidStage(int stageBp) {
        if (!validStage(stageBp)) {
            throw new BizException(CommonErrorCode.PARAM_MISSING,
                    "灰度档位必须是 " + STAGES_BP + " 之一（§8.4），当前 " + stageBp);
        }
    }

    /**
     * 下一档；已是全量返回 {@code null}。
     *
     * @throws BizException 非法档位
     */
    public static Integer nextStage(int currentStageBp) {
        assertValidStage(currentStageBp);
        int index = STAGES_BP.indexOf(currentStageBp);
        return index + 1 >= STAGES_BP.size() ? null : STAGES_BP.get(index + 1);
    }

    /**
     * 放量：必须逐档推进，不允许跳档（1% 直接跳 50% 等于跳过观察期）。
     *
     * @throws BizException 跳档或已全量
     */
    public static int promote(int currentStageBp, int requestedStageBp, Status status) {
        if (status != Status.RUNNING) {
            throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION,
                    "只有 RUNNING 状态可放量，当前 " + status + "（§8.4）");
        }
        assertValidStage(currentStageBp);
        assertValidStage(requestedStageBp);
        Integer next = nextStage(currentStageBp);
        if (next == null) {
            throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION,
                    "已达全量，不可继续放量（§8.4）");
        }
        if (requestedStageBp != next) {
            throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION,
                    "灰度必须逐档推进：当前 " + currentStageBp + " bp，下一档只能是 "
                            + next + " bp，不允许跳到 " + requestedStageBp + " bp（§8.4）");
        }
        return next;
    }

    /**
     * 一键回退校验：任何非 DRAFT 状态都必须能退。
     *
     * <p>"只有灰度没有回退，等于只减速不刹车"——所以这里刻意<b>不设</b>
     * "必须处于某档才能回退"的限制，运行中与全量后都能退。</p>
     *
     * @param previousReleaseNo 回退目标
     * @throws BizException 无回退目标或状态不允许
     */
    public static void assertRollbackAllowed(Status status, String previousReleaseNo) {
        if (status == Status.DRAFT) {
            throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION,
                    "草稿状态未生效，无需回退（§8.4）");
        }
        if (status == Status.ROLLED_BACK) {
            throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION,
                    "已回退的版本不能重复回退，如需再退请回退到更早版本（§8.4）");
        }
        if (previousReleaseNo == null || previousReleaseNo.isBlank()) {
            throw new BizException(CommonErrorCode.PARAM_MISSING,
                    "缺少回退目标版本，无法一键回退（§8.4 第 2344 行）");
        }
    }

    /**
     * 回退是否已就绪（有目标版本）。
     *
     * <p>用于列表页展示"回退"按钮是否可点，避免点了才报错。</p>
     */
    public static boolean rollbackReady(Status status, String previousReleaseNo) {
        return status != Status.DRAFT && status != Status.ROLLED_BACK
                && previousReleaseNo != null && !previousReleaseNo.isBlank();
    }

    /**
     * 回退后能否再次放量：不能，必须重新 start。
     *
     * <p>理由：回退说明该版本有问题，直接续放等于绕过复核。</p>
     *
     * @throws BizException 已回退状态尝试放量
     */
    public static void assertCanPromoteAfterRollback(Status status) {
        if (status == Status.ROLLED_BACK) {
            throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION,
                    "已回退的版本不能再次放量，请重新发起灰度（§8.4）");
        }
    }

    /** 全量是否已完成（10000 bp 且 RUNNING）。 */
    public static boolean completed(int stageBp, Status status) {
        return status == Status.RUNNING && stageBp == 10000;
    }
}
