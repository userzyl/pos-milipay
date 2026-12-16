package com.pay.milipay.merchant.domain.policy;

import com.pay.milipay.common.error.BizException;
import com.pay.milipay.common.error.CommonErrorCode;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;

/**
 * 进件号源场景校验（09 §9.4 ⑧ / §4.13.6）：所选类目要求的场景集合
 * ⊆ 号源已开通场景集合，否则拒绝进件。
 *
 * <p><b>映射数据现状</b>：{@code category} 表（平台库）当前没有"必备场景"列，
 * 类目→场景矩阵暂无数据源。本类按既有能力矩阵留出登记位：
 * 映射数据补录后在 {@link #REQUIRED_SCENES} 登记，即可参与校验；
 * 未登记类目只校验进件请求显式选择的 {@code sceneCode}（不为空时必须已开通）。
 * 该近似口径已在 S04 修复报告"§6.12 未做清单"列明。</p>
 */
public final class CategoryScenePolicy {

    /**
     * 类目编码 → 该类目进件必备的场景集合（§4.7 九种支付场景码）。
     * 当前无映射数据（category 表无场景列），保持空表；补录后生效。
     */
    private static final Map<String, Set<String>> REQUIRED_SCENES = Map.of();

    private CategoryScenePolicy() {
    }

    /** 该类目进件要求的场景集合 = 已登记映射 ∪ 显式 sceneCode。 */
    public static Set<String> requiredScenes(String categoryCode, String sceneCode) {
        Set<String> required = new LinkedHashSet<>(
                REQUIRED_SCENES.getOrDefault(categoryCode, Set.of()));
        if (sceneCode != null && !sceneCode.isBlank()) {
            required.add(sceneCode.trim());
        }
        return required;
    }

    /**
     * 校验号源已开通场景覆盖类目要求；不满足抛 NO_ROUTE，提示缺失项。
     *
     * @param required    类目要求的场景集合
     * @param opened      号源已开通场景集合（source_scene.opened=1 回执结果）
     * @param categoryCode 类目（提示用）
     * @param sourceNo    号源（提示用）
     */
    public static void assertCovered(Set<String> required, Set<String> opened,
                                     String categoryCode, String sourceNo) {
        if (required == null || required.isEmpty()) {
            return;
        }
        Set<String> available = opened == null ? Set.of() : opened;
        Set<String> missing = new LinkedHashSet<>(required);
        missing.removeAll(available);
        if (!missing.isEmpty()) {
            throw new BizException(CommonErrorCode.NO_ROUTE,
                    "号源场景不足：类目 " + categoryCode + " 要求场景 " + required
                            + "，号源 " + sourceNo + " 未开通 " + missing
                            + "（场景回执是唯一开通依据，§4.13.6）");
        }
    }
}
