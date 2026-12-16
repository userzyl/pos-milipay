package com.pay.milipay.merchant.service;

import com.pay.milipay.merchant.*;
import com.pay.milipay.merchant.service.*;
import com.pay.milipay.merchant.repository.*;
import com.pay.milipay.merchant.repository.model.*;

import com.pay.milipay.merchant.service.impl.MerchantAdminServiceImpl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.pay.milipay.common.error.BizException;
import com.pay.milipay.contracts.channel.ChannelQueryApi;
import com.pay.milipay.merchant.repository.model.DirectProfilePO;
import com.pay.milipay.merchant.repository.model.MchProfilePO;
import com.pay.milipay.merchant.repository.model.SpProfilePO;
import com.pay.milipay.merchant.repository.ApplymentRepository;
import com.pay.milipay.merchant.repository.DirectProfileRepository;
import com.pay.milipay.merchant.repository.MchProfileRepository;
import com.pay.milipay.merchant.repository.SpProfileRepository;
import com.pay.milipay.merchant.service.MerchantAdminService;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

/** P2-14 页面分页/详情查询：真实过滤参数、分页计数与不存在同形。 */
class MerchantAdminPageQueryTest {

    private MchProfileRepository mchMapper;
    private SpProfileRepository spMapper;
    private DirectProfileRepository directMapper;
    private AgentRelationRepository agentRelationRepository;
    private MerchantAdminService service;

    @BeforeEach
    void setUp() {
        mchMapper = mock(MchProfileRepository.class);
        spMapper = mock(SpProfileRepository.class);
        directMapper = mock(DirectProfileRepository.class);
        agentRelationRepository = mock(AgentRelationRepository.class);
        service = new MerchantAdminServiceImpl(mchMapper, spMapper, directMapper,
                mock(com.pay.milipay.merchant.repository.MchAppRepository.class),
                mock(com.pay.milipay.merchant.repository.WebhookEndpointRepository.class),
                mock(ApplymentRepository.class),
                agentRelationRepository,
                mock(com.pay.milipay.merchant.repository.PromoterRepository.class),
                mock(com.pay.milipay.merchant.repository.PromoterRelationRepository.class),
                mock(com.pay.milipay.merchant.repository.MchChangeRepository.class),
                mock(com.pay.milipay.merchant.repository.MerchantOutboxMessageRepository.class),
                mock(ChannelQueryApi.class),
                mock(org.springframework.beans.factory.ObjectProvider.class),
                mock(com.pay.milipay.merchant.repository.SpContractRepository.class),
                mock(com.pay.milipay.merchant.repository.SpDepositRepository.class));
    }

    @Test
    void serviceProviderPageReturnsTotalAndHasMore() {
        SpProfilePO sp = new SpProfilePO();
        sp.id = 1L;
        sp.spNo = "SP001";
        sp.tenantId = "t1";
        sp.spName = "服务商一";
        sp.status = "ENABLED";
        when(spMapper.selectCount(any())).thenReturn(25L);
        when(spMapper.selectList(any())).thenReturn(List.of(sp));

        var page = service.serviceProviders("ENABLED", "服务商", 1, 20);

        assertThat(page.total()).isEqualTo(25L);
        assertThat(page.hasMore()).isTrue();
        assertThat(page.list()).hasSize(1);
        assertThat(page.list().get(0).spNo()).isEqualTo("SP001");
    }

    @Test
    void serviceProviderDetailNotFoundUsesSameShapeError() {
        when(spMapper.selectOne(any())).thenReturn(null);
        assertThatThrownBy(() -> service.serviceProvider("t1", "SP404"))
                .isInstanceOfSatisfying(BizException.class,
                        e -> assertThat(e.errorCode().code()).isEqualTo("70300002"));
    }

    @Test
    void directMerchantPageJoinsMchProfileAndDirectProfile() {
        MchProfilePO mch = new MchProfilePO();
        mch.id = 2L;
        mch.tenantId = "t2";
        mch.mchNo = "M002";
        mch.mchName = "直连商户";
        mch.entryMode = "DIRECT";
        mch.status = "ACTIVE";
        DirectProfilePO direct = new DirectProfilePO();
        direct.tenantId = "t2";
        direct.mchNo = "M002";
        direct.settleMode = "T1";
        direct.channelCode = "WXPAY";
        direct.combinePayEnabled = 1;
        when(mchMapper.selectCount(any())).thenReturn(1L);
        when(mchMapper.selectList(any())).thenReturn(List.of(mch));
        when(directMapper.selectList(any())).thenReturn(List.of(direct));

        var page = service.directMerchants("ACTIVE", null, 1, 20);

        assertThat(page.hasMore()).isFalse();
        assertThat(page.list().get(0).mchName()).isEqualTo("直连商户");
        assertThat(page.list().get(0).settleMode()).isEqualTo("T1");
        assertThat(page.list().get(0).combinePayEnabled()).isEqualTo(1);
    }

    @Test
    void directMerchantDetailRejectsIndirectMerchant() {
        MchProfilePO indirect = new MchProfilePO();
        indirect.tenantId = "t3";
        indirect.mchNo = "M003";
        indirect.entryMode = "INDIRECT";
        when(mchMapper.selectOne(any())).thenReturn(indirect);

        assertThatThrownBy(() -> service.directMerchant("t3", "M003"))
                .isInstanceOfSatisfying(BizException.class,
                        e -> assertThat(e.errorCode().code()).isEqualTo("70300002"));
    }

    @Test
    void partnerAgentLevelAboveThreeRejected() {
        assertThatThrownBy(() -> service.partnerCreateAgent("t1", "SP1",
                new MerchantAdminService.AgentCreateCommand("P1", "C1", 4, "P1/C1")))
                .isInstanceOf(BizException.class);
    }

    @Test
    void pageSizeIsClampedToTwoHundred() {
        when(mchMapper.selectCount(any())).thenReturn(0L);
        when(mchMapper.selectList(any())).thenReturn(List.of());

        service.merchantPage(null, null, 1, 1);
        ArgumentCaptor<com.pay.milipay.merchant.repository.Query> small =
                ArgumentCaptor.forClass(com.pay.milipay.merchant.repository.Query.class);
        org.mockito.Mockito.verify(mchMapper).selectList(small.capture());
        assertThat(small.getValue().getSqlSegment()).contains("LIMIT 1");

        org.mockito.Mockito.clearInvocations(mchMapper);
        service.merchantPage(null, null, 1, 500);
        ArgumentCaptor<com.pay.milipay.merchant.repository.Query> large =
                ArgumentCaptor.forClass(com.pay.milipay.merchant.repository.Query.class);
        org.mockito.Mockito.verify(mchMapper).selectList(large.capture());
        assertThat(large.getValue().getSqlSegment()).contains("LIMIT 200").doesNotContain("LIMIT 500");
    }
}
