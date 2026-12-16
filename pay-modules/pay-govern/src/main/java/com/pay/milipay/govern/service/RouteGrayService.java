package com.pay.milipay.govern.service;

import com.pay.milipay.govern.domain.release.RouteGrayRelease;
import java.util.List;

/**
 * §8.4（第 2344 行）路由灰度放量与一键回退。
 *
 * <p>规则本体在 {@link RouteGrayRelease}；本接口只做落库与视图。</p>
 */
public interface RouteGrayService {

    /** 灰度发布视图。 */
    record GrayView(Long id, String releaseNo, String ruleCode, String spNo, int stageBp,
                    String status, String previousReleaseNo, boolean rollbackReady,
                    java.time.LocalDateTime startedAt, java.time.LocalDateTime rolledBackAt,
                    String rollbackReason) {
    }

    /** 发起灰度（DRAFT，1% 档）。 */
    GrayView start(String ruleCode, String spNo, String previousReleaseNo, String operator);

    /** 放量到下一档：必须逐档推进。 */
    GrayView promote(String releaseNo, int requestedStageBp, String operator);

    /** 一键回退到 {@code previous_release_no}。 */
    GrayView rollback(String releaseNo, String reason, String operator);

    GrayView detail(String releaseNo);

    List<GrayView> list(String ruleCode, String status);
}
