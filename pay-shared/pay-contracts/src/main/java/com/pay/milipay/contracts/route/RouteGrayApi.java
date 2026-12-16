package com.pay.milipay.contracts.route;

import java.util.List;

/**
 * 路由灰度只读契约（§8.4 L2344 / P0-20）。
 *
 * <p>灰度数据属于治理域（{@code route_gray_release}），路由引擎只依赖契约。
 * 引擎每次决策只读一次快照，按 {@code ruleCode + spNo} 命中；查不到即视为未配置灰度，
 * 保持全量行为。</p>
 */
public interface RouteGrayApi {

    String CONTRACT_VERSION = "v1";

    /**
     * 一条灰度发布。
     *
     * @param ruleCode 规则编号（对应 {@code route_rule.rule_no}）
     * @param spNo     服务商号；null 表示全平台
     * @param stageBp  档位基点：100=1% / 1000=10% / 5000=50% / 10000=全量
     * @param status   RUNNING / ROLLED_BACK / COMPLETED
     * @param releaseNo 灰度发布号
     */
    record GrayRule(String ruleCode, String spNo, int stageBp, String status, String releaseNo) {
    }

    /**
     * 读取当前生效的灰度快照：同一 (ruleCode, spNo) 只返回最新一条
     * （按发布 id 倒序），并包含 RUNNING / ROLLED_BACK / COMPLETED 三种状态。
     *
     * @return 灰度列表；不得返回 null
     */
    List<GrayRule> activeReleases();
}
