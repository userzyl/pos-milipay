package com.pay.milipay.govern.service.impl;

import com.pay.milipay.contracts.route.RouteGrayApi;
import com.pay.milipay.govern.repository.Query;
import com.pay.milipay.govern.repository.RouteGrayReleaseRepository;
import com.pay.milipay.govern.repository.model.RouteGrayReleasePO;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

/**
 * 路由灰度只读快照（P0-20）：路由引擎按 ruleCode + spNo 命中率分桶。
 *
 * <p>同一 (ruleCode, spNo) 只取最新一条发布（id 倒序）；spNo 为 NULL 的发布
 * 表示全平台。含 ROLLED_BACK / COMPLETED，供引擎区分"不应用/全量"。</p>
 */
@Service
@ConditionalOnProperty(prefix = "pay.govern", name = "enabled", havingValue = "true")
public class RouteGrayQueryServiceImpl implements RouteGrayApi {

    private final RouteGrayReleaseRepository repository;

    public RouteGrayQueryServiceImpl(RouteGrayReleaseRepository repository) {
        this.repository = repository;
    }

    @Override
    public List<GrayRule> activeReleases() {
        List<RouteGrayReleasePO> rows = repository.selectList(new Query<RouteGrayReleasePO>()
                .in("status", List.of("RUNNING", "ROLLED_BACK", "COMPLETED"))
                .orderByDesc("id"));
        List<GrayRule> result = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        for (RouteGrayReleasePO row : rows) {
            String key = row.ruleCode + "|" + (row.spNo == null ? "" : row.spNo);
            if (!seen.add(key)) {
                continue;
            }
            result.add(new GrayRule(row.ruleCode, row.spNo,
                    row.stageBp == null ? 0 : row.stageBp, row.status, row.releaseNo));
        }
        return result;
    }
}
