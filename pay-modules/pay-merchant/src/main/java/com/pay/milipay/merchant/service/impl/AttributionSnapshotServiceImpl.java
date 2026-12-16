package com.pay.milipay.merchant.service.impl;

import com.pay.milipay.merchant.service.*;
import com.pay.milipay.contracts.attribution.AttributionSnapshotApi;
import com.pay.milipay.contracts.channel.ChannelQueryApi;
import com.pay.milipay.merchant.repository.model.MchProfilePO;
import com.pay.milipay.merchant.repository.model.RateVersionPO;
import com.pay.milipay.merchant.repository.MchProfileRepository;
import com.pay.milipay.merchant.repository.RateVersionRepository;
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
public class AttributionSnapshotServiceImpl implements AttributionSnapshotService, AttributionSnapshotApi {

    private final MchProfileRepository mchProfileMapper;
    private final RateVersionRepository rateVersionMapper;
    private final ChannelQueryApi channelQueryApi;

    public AttributionSnapshotServiceImpl(MchProfileRepository mchProfileMapper,
                                      RateVersionRepository rateVersionMapper,
                                      ChannelQueryApi channelQueryApi) {
        this.mchProfileMapper = mchProfileMapper;
        this.rateVersionMapper = rateVersionMapper;
        this.channelQueryApi = channelQueryApi;
    }

    @Override
    public Optional<Snapshot> resolve(AttributionSnapshotApi.Query query) {
        if (query == null || isBlank(query.tenantId()) || isBlank(query.mchNo())
                || isBlank(query.appId()) || isBlank(query.channelCode())) {
            return Optional.empty();
        }
        MchProfilePO mch = mchProfileMapper.selectOne(new com.pay.milipay.merchant.repository.Query<MchProfilePO>()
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
        // P1-10：归属快照取成本版本实际渠道/号源，不直接回显请求入参。
        return Optional.of(new Snapshot(query.tenantId(), query.mchNo(), query.appId(), bizOwner,
                cost.get().ownerTenantId(), cost.get().channelCode(),
                cost.get().sourceNo() == null ? query.sourceNo() : cost.get().sourceNo(),
                cost.get().versionNo(), rate.versionNo, rate.rateBp == null ? 0 : rate.rateBp,
                rate.fixedFee, rate.capFee, LocalDateTime.now()));
    }

    /** 当前生效费率版本：状态 EFFECTIVE 且已生效，取最新。 */
    private RateVersionPO currentRate(String tenantId, String mchNo) {
        return rateVersionMapper.selectOne(new com.pay.milipay.merchant.repository.Query<RateVersionPO>()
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
