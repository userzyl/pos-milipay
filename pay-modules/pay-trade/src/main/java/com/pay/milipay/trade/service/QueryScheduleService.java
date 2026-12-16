package com.pay.milipay.trade.service;

import com.pay.milipay.trade.repository.QueryScheduleRepository;
import com.pay.milipay.trade.repository.model.QuerySchedulePO;
import java.time.LocalDateTime;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

/**
 * S06：按单查单梯度（§9.3）。
 *
 * <p>两套梯度<b>不合并</b>，按场景选择：
 * <ul>
 *   <li>用户在场主链路（{@link #MAIN_LADDER}）：1s/3s/10s/30s/2min/10min/30min；</li>
 *   <li>跨日差错补单（{@link #CROSS_DAY_LADDER}）：1min/5min/15min/1h/6h/24h。</li>
 * </ul>
 * 选择规则由调用方判定（订单创建日与当前日不同即跨日），本服务只保证
 * “一条支付单只走一套梯度”：首次推进写入 sceneKind，后续沿用同一套，不中途切换。</p>
 *
 * <p>无计划行视为首查；梯度耗尽后置 exhausted，由调用方入异常池。</p>
 */
@Service
@ConditionalOnProperty(prefix = "pay.trade", name = "enabled", havingValue = "true")
public class QueryScheduleService {

    /** 用户在场主链路：1s/3s/10s/30s/2min/10min/30min（秒）。 */
    public static final long[] MAIN_LADDER = {1, 3, 10, 30, 120, 600, 1800};

    /** 跨日差错补单：1min/5min/15min/1h/6h/24h（秒）。 */
    public static final long[] CROSS_DAY_LADDER = {60, 300, 900, 3600, 21600, 86400};

    /** 梯度种类：主链路（用户在场）。 */
    public static final String KIND_MAIN = "MAIN";
    /** 梯度种类：跨日补单（用户不在场）。 */
    public static final String KIND_CROSS_DAY = "CROSS_DAY";

    private final QueryScheduleRepository repository;

    public QueryScheduleService(QueryScheduleRepository repository) {
        this.repository = repository;
    }

    /** 无计划行或 next_query_at 已到返回 true；耗尽返回 false。 */
    public boolean due(String tenantId, String payNo, LocalDateTime now) {
        if (tenantId == null || payNo == null) {
            return false;
        }
        QuerySchedulePO po = repository.selectByPayNo(tenantId, payNo);
        if (po == null) {
            return true;
        }
        if (po.exhausted != null && po.exhausted == 1) {
            return false;
        }
        return po.nextQueryAt == null || !po.nextQueryAt.isAfter(now);
    }

    /** 主链路梯度推进（兼容既有调用）。 */
    public boolean advance(String tenantId, String payNo, String scene, LocalDateTime now) {
        return advance(tenantId, payNo, scene, now, false);
    }

    /**
     * 推进一阶；返回是否已耗尽。
     *
     * @param crossDay true=跨日差错补单（六阶）；false=用户在场主链路（七阶）
     */
    public boolean advance(String tenantId, String payNo, String scene, LocalDateTime now,
                           boolean crossDay) {
        QuerySchedulePO po = repository.selectByPayNo(tenantId, payNo);
        // 一条支付单只走一套梯度：已有计划行时沿用其 sceneKind，避免跨日判定变化导致中途换表。
        long[] ladder = resolveLadder(po, crossDay);
        String kind = resolveKind(po, crossDay);
        int nextStage = po == null || po.stage == null ? 0 : po.stage + 1;
        boolean exhausted = nextStage >= ladder.length;
        LocalDateTime next = exhausted ? null
                : now.plusSeconds(ladder[Math.min(nextStage, ladder.length - 1)]);
        if (po == null) {
            QuerySchedulePO created = new QuerySchedulePO();
            created.tenantId = tenantId;
            created.payNo = payNo;
            created.sceneKind = kind;
            created.attemptNo = 1;
            created.stage = nextStage;
            created.nextQueryAt = next;
            created.exhausted = exhausted ? 1 : 0;
            created.createdBy = "scheduler";
            repository.insert(created);
        } else {
            repository.advance(tenantId, payNo, nextStage, next, exhausted ? 1 : 0);
        }
        return exhausted;
    }

    /** 当前计划应使用的梯度长度（无计划行按本次 crossDay 选择）。 */
    public long[] ladderOf(String tenantId, String payNo, boolean crossDay) {
        return resolveLadder(repository.selectByPayNo(tenantId, payNo), crossDay);
    }

    private static long[] resolveLadder(QuerySchedulePO po, boolean crossDay) {
        if (po != null) {
            return KIND_CROSS_DAY.equalsIgnoreCase(po.sceneKind) ? CROSS_DAY_LADDER
                    : KIND_MAIN.equalsIgnoreCase(po.sceneKind) ? MAIN_LADDER
                    : (crossDay ? CROSS_DAY_LADDER : MAIN_LADDER);
        }
        return crossDay ? CROSS_DAY_LADDER : MAIN_LADDER;
    }

    private static String resolveKind(QuerySchedulePO po, boolean crossDay) {
        if (po != null && po.sceneKind != null && !po.sceneKind.isBlank()) {
            return po.sceneKind;
        }
        return crossDay ? KIND_CROSS_DAY : KIND_MAIN;
    }
}
