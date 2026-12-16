package com.pay.milipay.risk.service;

import com.pay.milipay.contracts.risk.RiskLevelApi;
import com.pay.milipay.risk.domain.enums.RiskGrade;
import com.pay.milipay.risk.domain.policy.RiskLinkagePolicy;
import com.pay.milipay.risk.repository.Query;
import com.pay.milipay.risk.repository.RiskLevelRepository;
import com.pay.milipay.risk.repository.model.RiskLevelPO;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

/**
 * 风险等级联动契约实现（§12.3 / B-19）。
 *
 * <p>原实现只有 {@code RiskPolicy} 定义、无人读取，导致"等级评了但不产生约束"（DEV-25）。
 * 这里把等级翻译成四项联动值，供 pay-settle（分账/结算）与划付侧消费。</p>
 *
 * <p>关于"单笔 / 日累计双限"的归属：额度存在商户域的 {@code merchant_limit}（租户库）。
 * 风险域不跨库读它，改为由<b>已持有额度的调用方</b>通过
 * {@link #linkageOf(String, String, Long, Long)} 传入——这样既不用双库读，
 * 也不伪造"零限额"。单参重载返回 null 表示"本域未取得额度"，调用方必须按 fail-closed 处理高风险。</p>
 */
@Service
@ConditionalOnProperty(prefix = "pay.risk", name = "enabled", havingValue = "true")
public class RiskLevelApiImpl implements RiskLevelApi {

    private final RiskLevelRepository levelRepository;

    public RiskLevelApiImpl(RiskLevelRepository levelRepository) {
        this.levelRepository = levelRepository;
    }

    @Override
    public Linkage linkageOf(String tenantId, String mchNo) {
        return linkageOf(tenantId, mchNo, null, null);
    }

    /**
     * 带额度来源的联动查询。调用方（分账 / 划付 / 结算）从 {@code merchant_limit} 取到额度后传入，
     * 使高风险四项中的"双限"有真实取值，而不是空占位。
     */
    public Linkage linkageOf(String tenantId, String mchNo, Long singleLimitFen, Long dailyLimitFen) {
        if (tenantId == null || tenantId.isBlank() || mchNo == null || mchNo.isBlank()) {
            // 缺上下文不下"放行"结论：按最严 HIGH；额度为 null 时由调用方 fail-closed
            return toLinkage(RiskLinkagePolicy.of("HIGH"), singleLimitFen, dailyLimitFen);
        }
        RiskLevelPO latest = levelRepository.selectOne(new Query<RiskLevelPO>()
                .eq("tenant_id", tenantId).eq("mch_no", mchNo)
                .orderByDesc("changed_at", "id").last("LIMIT 1"));
        String raw = latest == null ? RiskGrade.LOW.code() : latest.level;
        return toLinkage(RiskLinkagePolicy.of(raw), singleLimitFen, dailyLimitFen);
    }

    private Linkage toLinkage(RiskLinkagePolicy.RiskLevelApiLinkage base,
                              Long singleLimitFen, Long dailyLimitFen) {
        return new Linkage(base.grade(), base.settlementDays(), singleLimitFen, dailyLimitFen,
                base.allowNewReceiver(), base.dualReview());
    }
}
