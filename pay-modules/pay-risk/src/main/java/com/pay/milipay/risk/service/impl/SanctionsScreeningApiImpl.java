package com.pay.milipay.risk.service.impl;

import com.pay.milipay.contracts.risk.SanctionsScreeningApi;
import com.pay.milipay.risk.domain.support.RiskHash;
import com.pay.milipay.risk.repository.Query;
import com.pay.milipay.risk.repository.RiskListRepository;
import com.pay.milipay.risk.repository.model.RiskListPO;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

/**
 * 名单筛查：制裁/PEP/黑/观察名单按 SHA-256 比对，命中只回脱敏摘要。
 * 查询异常返回 FAILED，调用方必须阻断进件，不得当 CLEAR。
 */
@Service
@ConditionalOnProperty(prefix = "pay.risk", name = "enabled", havingValue = "true")
public class SanctionsScreeningApiImpl implements SanctionsScreeningApi {

    private static final List<String> LIST_TYPES =
            List.of("SANCTION", "PEP", "BLACK", "WATCH");

    private final RiskListRepository listMapper;

    public SanctionsScreeningApiImpl(RiskListRepository listMapper) {
        this.listMapper = listMapper;
    }

    @Override
    public Result screen(Query query) {
        String ref = "SCR" + System.currentTimeMillis()
                + UUID.randomUUID().toString().substring(0, 4);
        if (query == null || (isBlank(query.name()) && isBlank(query.idNo()))) {
            return new Result(Status.FAILED, List.of(), ref);
        }
        try {
            String objectType = isBlank(query.objectType()) ? "USER" : query.objectType();
            List<com.pay.milipay.risk.repository.Query<RiskListPO>> queries = new ArrayList<>();
            if (!isBlank(query.name())) {
                queries.add(hashQuery(query.name(), objectType));
            }
            if (!isBlank(query.idNo())) {
                queries.add(hashQuery(query.idNo(), objectType));
            }
            List<Hit> hits = new ArrayList<>();
            for (com.pay.milipay.risk.repository.Query<RiskListPO> q : queries) {
                for (RiskListPO po : listMapper.selectList(q)) {
                    hits.add(new Hit(po.listType, po.objectMask,
                            "命中名单 " + po.listType + "（" + po.source + "）"));
                }
            }
            return new Result(hits.isEmpty() ? Status.CLEAR : Status.HIT, hits, ref);
        } catch (RuntimeException e) {
            return new Result(Status.FAILED, List.of(), ref);
        }
    }

    private com.pay.milipay.risk.repository.Query<RiskListPO> hashQuery(String value, String objectType) {
        return new com.pay.milipay.risk.repository.Query<RiskListPO>()
                .in("list_type", LIST_TYPES)
                .eq("object_type", objectType)
                .eq("object_hash", RiskHash.sha256Hex(value.trim()))
                .eq("status", "ACTIVE")
                .and(w -> w.isNull("expire_at").or().gt("expire_at", LocalDateTime.now()));
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }
}
