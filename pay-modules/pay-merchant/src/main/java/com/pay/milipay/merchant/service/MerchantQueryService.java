package com.pay.milipay.merchant.service;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.pay.milipay.contracts.merchant.MerchantQueryApi;
import com.pay.milipay.merchant.entity.MchProfilePO;
import com.pay.milipay.merchant.mapper.MchProfileMapper;
import java.util.Optional;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

/**
 * 商户只读契约实现，供 trade/risk/settle 使用；查询显式带 tenant 谓词，避免跨租户。
 */
@Service
@ConditionalOnProperty(prefix = "pay.merchant", name = "enabled", havingValue = "true")
public class MerchantQueryService implements MerchantQueryApi {

    private final MchProfileMapper mchProfileMapper;

    public MerchantQueryService(MchProfileMapper mchProfileMapper) {
        this.mchProfileMapper = mchProfileMapper;
    }

    @Override
    public Optional<MerchantSnapshot> find(String tenantId, String mchNo) {
        MchProfilePO po = mchProfileMapper.selectOne(new QueryWrapper<MchProfilePO>()
                .eq("tenant_id", tenantId).eq("mch_no", mchNo).last("LIMIT 1"));
        if (po == null) return Optional.empty();
        return Optional.of(new MerchantSnapshot(po.mchNo, po.tenantId, po.spNo, po.status,
                po.entryMode, po.categoryCode, po.riskLevel));
    }
}
