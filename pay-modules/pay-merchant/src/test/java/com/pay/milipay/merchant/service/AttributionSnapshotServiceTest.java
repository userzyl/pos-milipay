package com.pay.milipay.merchant.service;

import com.pay.milipay.merchant.*;
import com.pay.milipay.merchant.service.*;
import com.pay.milipay.merchant.repository.*;
import com.pay.milipay.merchant.repository.model.*;

import com.pay.milipay.merchant.service.impl.AttributionSnapshotServiceImpl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

import com.pay.milipay.contracts.attribution.AttributionSnapshotApi;
import com.pay.milipay.contracts.channel.ChannelQueryApi;
import com.pay.milipay.merchant.repository.model.MchProfilePO;
import com.pay.milipay.merchant.repository.model.RateVersionPO;
import com.pay.milipay.merchant.repository.MchProfileRepository;
import com.pay.milipay.merchant.repository.RateVersionRepository;
import com.pay.milipay.merchant.service.AttributionSnapshotService;
import java.time.LocalDateTime;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class AttributionSnapshotServiceTest {

    @Mock
    private MchProfileRepository mchProfileMapper;
    @Mock
    private RateVersionRepository rateVersionMapper;
    @Mock
    private ChannelQueryApi channelQueryApi;

    private AttributionSnapshotService service() {
        return new AttributionSnapshotServiceImpl(mchProfileMapper, rateVersionMapper, channelQueryApi);
    }

    private AttributionSnapshotApi.Query query() {
        return new AttributionSnapshotApi.Query("T0001", "M0001", "APP1", "WXPAY", "S1");
    }

    @Test
    void resolves_all_versions_and_owners() {
        MchProfilePO mch = new MchProfilePO();
        mch.tenantId = "T0001";
        mch.mchNo = "M0001";
        mch.spNo = "SP0001";
        RateVersionPO rate = new RateVersionPO();
        rate.versionNo = "RV1";
        rate.rateBp = 30;
        rate.fixedFee = 10L;
        rate.capFee = 500L;
        ChannelQueryApi.CostSnapshot cost = new ChannelQueryApi.CostSnapshot(
                "WXPAY", "S1", "CV1", "SP0002", LocalDateTime.now());
        when(mchProfileMapper.selectOne(any())).thenReturn(mch);
        when(rateVersionMapper.selectOne(any())).thenReturn(rate);
        when(channelQueryApi.currentCost(eq("WXPAY"), eq("S1"))).thenReturn(Optional.of(cost));

        AttributionSnapshotApi.Snapshot snapshot = service().resolve(query()).orElseThrow();

        assertThat(snapshot.bizOwner()).isEqualTo("SP0001");
        assertThat(snapshot.routeOwner()).isEqualTo("SP0002");
        assertThat(snapshot.costVersion()).isEqualTo("CV1");
        assertThat(snapshot.rateVersion()).isEqualTo("RV1");
        assertThat(snapshot.rateBp()).isEqualTo(30);
    }

    @Test
    void missing_cost_version_returns_empty_instead_of_placeholder() {
        MchProfilePO mch = new MchProfilePO();
        mch.spNo = "SP0001";
        when(mchProfileMapper.selectOne(any())).thenReturn(mch);
        when(channelQueryApi.currentCost(eq("WXPAY"), eq("S1"))).thenReturn(Optional.empty());

        assertThat(service().resolve(query())).isEmpty();
    }

    @Test
    void missing_rate_version_returns_empty() {
        MchProfilePO mch = new MchProfilePO();
        mch.spNo = "SP0001";
        when(mchProfileMapper.selectOne(any())).thenReturn(mch);
        when(channelQueryApi.currentCost(eq("WXPAY"), eq("S1"))).thenReturn(Optional.of(
                new ChannelQueryApi.CostSnapshot("WXPAY", "S1", "CV1", "SP0002", LocalDateTime.now())));
        when(rateVersionMapper.selectOne(any())).thenReturn(null);

        assertThat(service().resolve(query())).isEmpty();
    }
}
