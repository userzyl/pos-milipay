package com.pay.milipay.merchant.service;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.pay.milipay.contracts.attribution.AttributionSnapshotApi;
import com.pay.milipay.contracts.channel.ChannelQueryApi;
import com.pay.milipay.merchant.entity.MchProfilePO;
import com.pay.milipay.merchant.entity.RateVersionPO;
import com.pay.milipay.merchant.mapper.MchProfileMapper;
import com.pay.milipay.merchant.mapper.RateVersionMapper;
import java.time.LocalDateTime;
import java.util.Optional;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

/**
 * 归属快照聚合实现（P2-07 D4）。
 *
 * <p>把商户商务归属、渠道成本版本、商户费率版本一次取齐，供 trade 下单同事务冻结。
 * 任一版本缺失返回 empty，不生成占位版本；成本/费率读取只经只读 Mapper 或契约，
 * 不写渠道/商户表。</p>
 */
@Service
@ConditionalOnProperty(prefix = "pay.merchant", name = "enabled", havingValue = "true")
public class AttributionSnapshotService implements AttributionSnapshotApi {

    private final MchProfileMapper mchProfileMapper;
    private final RateVersionMapper rateVersionMapper;
    private final ChannelQueryApi channelQueryApi;

    public AttributionSnapshotService(MchProfileMapper mchProfileMapper,
                                      RateVersionMapper rateVersionMapper,
                                      ChannelQueryApi channelQueryApi) {
        this.mchProfileMapper = mchProfileMapper;
        this.rateVersionMapper = rateVersionMapper;
        this.channelQueryApi = channelQueryApi;
    }

    @Override
    public Optional<Snapshot> resolve(Query query) {
        if (query == null || isBlank(query.tenantId()) || isBlank(query.mchNo())
                || isBlank(query.appId()) || isBlank(query.channelCode())) {
            return Optional.empty();
        }
        MchProfilePO mch = mchProfileMapper.selectOne(new QueryWrapper<MchProfilePO>()
                .eq("tenant_id", query.tenantId()).eq("mch_no", query.mchNo()).last("LIMIT 1"));
        if (mch == null) {
            return Optional.empty();
        }
        Optional<ChannelQueryApi.CostSnapshot> cost = channelQueryApi.currentCost(
                query.channelCode(), query.sourceNo());
        if (cost.isEmpty()) {
            return Optional.empty();
        }
        RateVersionPO rate = currentRate(query.tenantId(), query.mchNo());
        if (rate == null) {
            return Optional.empty();
        }
        String bizOwner = isBlank(mch.spNo) ? "0" : mch.spNo;
        return Optional.of(new Snapshot(query.tenantId(), query.mchNo(), query.appId(), bizOwner,
                cost.get().ownerTenantId(), query.channelCode(), query.sourceNo(),
                cost.get().versionNo(), rate.versionNo, rate.rateBp == null ? 0 : rate.rateBp,
                rate.fixedFee, rate.capFee, LocalDateTime.now()));
    }

    /** 当前生效费率版本：状态 EFFECTIVE 且已生效，取最新。 */
    private RateVersionPO currentRate(String tenantId, String mchNo) {
        return rateVersionMapper.selectOne(new QueryWrapper<RateVersionPO>()
                .eq("tenant_id", tenantId).eq("mch_no", mchNo)
                .eq("status", "EFFECTIVE")
                .le("effective_from", LocalDateTime.now())
                .orderByDesc("effective_from").orderByDesc("id")
                .last("LIMIT 1"));
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }
}
