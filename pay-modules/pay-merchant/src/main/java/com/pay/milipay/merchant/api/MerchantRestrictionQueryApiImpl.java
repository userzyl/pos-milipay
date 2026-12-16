package com.pay.milipay.merchant.api;

import com.pay.milipay.merchant.repository.MerchantDispositionRepository;
import com.pay.milipay.merchant.repository.Query;
import com.pay.milipay.merchant.repository.model.MerchantDispositionPO;
import java.time.LocalDateTime;
import java.util.List;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

/**
 * 限制新增查询实现（§6.9）：只读 disposition_record，未到期（deadline > now）即生效。
 *
 * <p>fail-open 仅限"查询缺失不影响既有交易"：本实现不会把查不到当成限制；
 * 交易侧是否 fail-closed 由其自身决定，本接口只如实返回数据。</p>
 */
@Service
@ConditionalOnProperty(prefix = "pay.merchant", name = "enabled", havingValue = "true")
public class MerchantRestrictionQueryApiImpl implements MerchantRestrictionQueryApi {

    private final MerchantDispositionRepository dispositionRepository;

    public MerchantRestrictionQueryApiImpl(MerchantDispositionRepository dispositionRepository) {
        this.dispositionRepository = dispositionRepository;
    }

    @Override
    public boolean restricted(String tenantId, String mchNo, String scope, String scopeValue) {
        return !query(tenantId, mchNo, scope, scopeValue).isEmpty();
    }

    @Override
    public List<Restriction> activeRestrictions(String tenantId, String mchNo) {
        return dispositionRepository.selectList(activeQuery(tenantId, mchNo)
                        .orderByDesc("id"))
                .stream().map(this::toView).toList();
    }

    private List<MerchantDispositionPO> query(String tenantId, String mchNo, String scope,
                                              String scopeValue) {
        Query<MerchantDispositionPO> query = activeQuery(tenantId, mchNo);
        if (scope != null && !scope.isBlank()) {
            String normalized = scope.trim().toUpperCase(java.util.Locale.ROOT);
            query.eq("scope", normalized);
            if ("MERCHANT".equals(normalized)) {
                // MERCHANT 档按商户号匹配：历史数据 scope_value 可能为空。
                query.and(w -> w.eq("scope_value", scopeValue == null ? mchNo : scopeValue)
                        .or().eq("mch_no", mchNo));
            } else if (scopeValue != null && !scopeValue.isBlank()) {
                query.eq("scope_value", scopeValue);
            }
        }
        return dispositionRepository.selectList(query.orderByDesc("id").last("LIMIT 200"));
    }

    private Query<MerchantDispositionPO> activeQuery(String tenantId, String mchNo) {
        Query<MerchantDispositionPO> query = new Query<>();
        if (tenantId != null && !tenantId.isBlank()) {
            query.eq("tenant_id", tenantId);
        }
        if (mchNo != null && !mchNo.isBlank()) {
            query.eq("mch_no", mchNo);
        }
        // 只增不改：到期靠 deadline 过滤，过期记录不再生效。
        query.gt("deadline", LocalDateTime.now());
        return query;
    }

    private Restriction toView(MerchantDispositionPO po) {
        return new Restriction(po.dispositionNo, po.tenantId, po.mchNo, po.scope, po.scopeValue,
                po.reason, po.deadline);
    }
}
