package com.pay.milipay.govern.controller.dto;

import com.pay.milipay.govern.service.RouteGrayService;

/** 路由灰度发布视图（§8.4 第 2344 行）。 */
public record RouteGrayVo(String releaseNo, String ruleCode, String spNo, int stageBp,
                          String status, String previousReleaseNo, boolean rollbackReady,
                          String startedAt, String rolledBackAt, String rollbackReason) {

    public static RouteGrayVo of(RouteGrayService.GrayView view) {
        return new RouteGrayVo(view.releaseNo(), view.ruleCode(), view.spNo(), view.stageBp(),
                view.status(), view.previousReleaseNo(), view.rollbackReady(),
                view.startedAt() == null ? null : view.startedAt().toString(),
                view.rolledBackAt() == null ? null : view.rolledBackAt().toString(),
                view.rollbackReason());
    }
}
