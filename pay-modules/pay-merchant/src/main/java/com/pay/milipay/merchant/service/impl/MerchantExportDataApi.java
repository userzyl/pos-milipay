package com.pay.milipay.merchant.service.impl;

import com.pay.milipay.common.api.PageResult;
import com.pay.milipay.contracts.govern.ExportDataApi;
import com.pay.milipay.merchant.repository.Query;
import com.pay.milipay.merchant.repository.RateVersionRepository;
import com.pay.milipay.merchant.repository.model.RateVersionPO;
import com.pay.milipay.merchant.service.MerchantAdminService;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

/**
 * 服务商/商户/直连导出数据端口（B1 导出槽位，P-OP-02/03/04）。
 *
 * <p>字段对齐 01/08 页面主列表：服务商补保证金，商户补风险等级与生效费率；直连主列表
 * 仅需号/名/状态，保持原样。分页复用列表服务（B6A-P2-1）。</p>
 */
@Service
@ConditionalOnProperty(prefix = "pay.merchant", name = "enabled", havingValue = "true")
public class MerchantExportDataApi implements ExportDataApi {

    private static final int PAGE = 100;

    private final MerchantAdminService service;
    private final RateVersionRepository rateVersionRepository;

    public MerchantExportDataApi(MerchantAdminService service,
                                 RateVersionRepository rateVersionRepository) {
        this.service = service;
        this.rateVersionRepository = rateVersionRepository;
    }

    @Override
    public boolean supports(String kind) {
        return SERVICE_PROVIDERS.equals(kind) || MERCHANTS.equals(kind)
                || DIRECT_MERCHANTS.equals(kind);
    }

    @Override
    public List<Map<String, Object>> rows(String kind, Map<String, Object> filters, int limit) {
        String status = filters == null || filters.get("status") == null
                ? null : filters.get("status").toString();
        List<Map<String, Object>> rows = new ArrayList<>();
        Map<String, RateVersionPO> rates = MERCHANTS.equals(kind) ? effectiveRates() : Map.of();
        int page = 1;
        while (rows.size() < limit) {
            if (SERVICE_PROVIDERS.equals(kind)) {
                PageResult<MerchantAdminService.SpView> result =
                        service.serviceProviders(status, null, page, PAGE);
                result.list().forEach(sp -> rows.add(row("sp_no", sp.spNo(), "sp_name", sp.spName(),
                        "tenant_id", sp.tenantId(), "status", sp.status(),
                        "agent_level", sp.agentLevel(), "parent_sp_no", sp.parentSpNo(),
                        "guarantee_amount", sp.guaranteeAmount())));
                if (!result.hasMore() || result.list().isEmpty()) break;
            } else if (MERCHANTS.equals(kind)) {
                PageResult<MerchantAdminService.MchView> result =
                        service.merchantPage(status, null, page, PAGE);
                result.list().forEach(m -> {
                    RateVersionPO rate = rates.get(key(m.tenantId(), m.mchNo()));
                    rows.add(row("mch_no", m.mchNo(), "mch_name", m.mchName(),
                            "tenant_id", m.tenantId(), "sp_no", m.spNo(), "status", m.status(),
                            "risk_level", m.riskLevel(), "entry_mode", m.entryMode(),
                            "category_code", m.categoryCode(),
                            "rate_version_no", rate == null ? null : rate.versionNo,
                            "rate_bp", rate == null ? null : rate.rateBp));
                });
                if (!result.hasMore() || result.list().isEmpty()) break;
            } else {
                PageResult<MerchantAdminService.DirectMchView> result =
                        service.directMerchants(status, null, page, PAGE);
                result.list().forEach(m -> rows.add(row("mch_no", m.mchNo(), "mch_name", m.mchName(),
                        "tenant_id", m.tenantId(), "status", m.status())));
                if (!result.hasMore() || result.list().isEmpty()) break;
            }
            page++;
        }
        return rows.size() > limit ? rows.subList(0, limit) : rows;
    }

    /**
     * 当前生效费率索引（tenant_id + mch_no → 最新 EFFECTIVE 版本）。
     * 一次加载后内存匹配，避免逐行查询；费率是小表，导出为管理端低频动作。
     */
    private Map<String, RateVersionPO> effectiveRates() {
        Map<String, RateVersionPO> rates = new HashMap<>();
        List<RateVersionPO> versions = rateVersionRepository.selectList(
                new Query<RateVersionPO>()
                        .eq("status", "EFFECTIVE")
                        .le("effective_from", LocalDateTime.now())
                        .orderByDesc("effective_from", "id"));
        for (RateVersionPO version : versions) {
            rates.putIfAbsent(key(version.tenantId, version.mchNo), version);
        }
        return rates;
    }

    private static String key(String tenantId, String mchNo) {
        return tenantId + "|" + mchNo;
    }

    private static Map<String, Object> row(Object... kv) {
        Map<String, Object> row = new LinkedHashMap<>();
        for (int i = 0; i + 1 < kv.length; i += 2) row.put((String) kv[i], kv[i + 1]);
        return row;
    }
}
