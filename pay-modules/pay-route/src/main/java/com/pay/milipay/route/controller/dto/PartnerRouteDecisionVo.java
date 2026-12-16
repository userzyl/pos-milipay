package com.pay.milipay.route.controller.dto;

import java.util.List;

/**
 * 服务商端路由预览 VO（P-SP-04 / B3B-P1-1 白名单）。
 *
 * <p>只暴露自己号源的排序结果：候选不含成本与权重，不返回 totalWeight；
 * 淘汰原因保留为排障信息。底层 {@code RouteApi.RouteDecision} 不对前端直接输出。</p>
 */
public record PartnerRouteDecisionVo(boolean ok, String selectedSourceNo, String selectedChannelCode,
                                     String noRouteReason, List<PartnerRouteCandidateVo> candidates,
                                     List<PartnerRouteEliminationVo> eliminated, long elapsedMs) {
}
