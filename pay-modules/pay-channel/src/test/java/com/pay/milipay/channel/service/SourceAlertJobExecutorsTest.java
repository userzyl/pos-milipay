package com.pay.milipay.channel.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.pay.milipay.channel.repository.SourceCredentialRepository;
import com.pay.milipay.channel.repository.SourceParamRepository;
import com.pay.milipay.channel.repository.SourceRepository;
import com.pay.milipay.channel.repository.model.SourceCredentialPO;
import com.pay.milipay.channel.repository.model.SourcePO;
import com.pay.milipay.channel.repository.model.SourceParamPO;
import com.pay.milipay.contracts.govern.AlertApi;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;

/** P0-13：T-31 只巡检告警不评分；T-32 30/15/7 三级告警、过期停用、去重。 */
class SourceAlertJobExecutorsTest {

    private static SourcePO source(String no, String status, BigDecimal successRate, Integer unknown) {
        SourcePO po = new SourcePO();
        po.sourceNo = no;
        po.status = status;
        po.successRate = successRate;
        po.unknownCnt = unknown;
        return po;
    }

    private static <T> ObjectProvider<T> provider(T value) {
        ObjectProvider<T> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(value);
        return provider;
    }

    @Test
    void t31AlertsOnLowSuccessAndUnknownAndDeduplicates() {
        SourceRepository sources = mock(SourceRepository.class);
        when(sources.selectList(any())).thenReturn(List.of(
                source("S1", "EFFECTIVE", new BigDecimal("0.50"), 0),
                source("S2", "EFFECTIVE", new BigDecimal("0.99"), 3)));
        AlertApi alertApi = mock(AlertApi.class);
        when(alertApi.existsOpen(any(), any())).thenReturn(false);

        var result = new SourceHealthRefreshJobExecutor(sources, mock(SourceReadinessService.class), provider(alertApi)).execute(0);

        assertThat(result.success()).isTrue();
        assertThat(result.total()).isEqualTo(2);
        verify(alertApi).raise("P1", "SOURCE_SUCCESS_RATE_LOW", "S1");
        verify(alertApi).raise("P1", "SOURCE_UNKNOWN_HIGH", "S2");
    }

    @Test
    void t31DoesNotAlertHealthySourceOrWriteHealthScore() {
        SourceRepository sources = mock(SourceRepository.class);
        SourcePO healthy = source("S1", "EFFECTIVE", new BigDecimal("0.99"), 0);
        when(sources.selectList(any())).thenReturn(List.of(healthy));
        AlertApi alertApi = mock(AlertApi.class);

        new SourceHealthRefreshJobExecutor(sources, mock(SourceReadinessService.class), provider(alertApi)).execute(0);

        verify(alertApi, never()).raise(any(), any(), any());
        assertThat(healthy.healthScore).isNull();
    }

    @Test
    void t31AlertsOnNotReadySources() {
        SourceRepository sources = mock(SourceRepository.class);
        when(sources.selectList(any())).thenReturn(List.of());
        SourceReadinessService readiness = mock(SourceReadinessService.class);
        when(readiness.check()).thenReturn(List.of(new SourceReadinessService.ReadinessIssue(
                "S1", "WXPAY", List.of("缺生效路由权重"))));
        AlertApi alertApi = mock(AlertApi.class);
        when(alertApi.existsOpen(any(), any())).thenReturn(false);

        new SourceHealthRefreshJobExecutor(sources, readiness, provider(alertApi)).execute(0);

        verify(alertApi).raise("P1", "SOURCE_NOT_READY", "S1");
    }

    private static SourceCredentialPO credential(String sourceNo, LocalDateTime expireAt) {
        SourceCredentialPO po = new SourceCredentialPO();
        po.sourceNo = sourceNo;
        po.status = "ACTIVE";
        po.expireAt = expireAt;
        return po;
    }

    private static SourceParamPO param(String sourceNo, LocalDateTime certExpireAt) {
        SourceParamPO po = new SourceParamPO();
        po.sourceNo = sourceNo;
        po.certExpireAt = certExpireAt;
        return po;
    }

    @Test
    void t32AlertsAtSevenFifteenThirtyDayTiers() {
        SourceRepository sources = mock(SourceRepository.class);
        SourceCredentialRepository credentials = mock(SourceCredentialRepository.class);
        SourceParamRepository params = mock(SourceParamRepository.class);
        LocalDateTime now = LocalDateTime.now();
        when(credentials.selectList(any())).thenReturn(List.of(
                credential("S7", now.plusDays(6)),
                credential("S15", now.plusDays(12)),
                credential("S30", now.plusDays(25))));
        when(params.selectList(any())).thenReturn(List.of());
        when(sources.selectOne(any())).thenReturn(null);
        AlertApi alertApi = mock(AlertApi.class);
        when(alertApi.existsOpen(any(), any())).thenReturn(false);

        var result = new CredentialExpiryAlertJobExecutor(sources, credentials, params,
                provider(alertApi)).execute(0);

        assertThat(result.success()).isTrue();
        verify(alertApi).raise(eq("P1"), eq("SOURCE_CERT_EXPIRE_7"), any());
        verify(alertApi).raise(eq("P1"), eq("SOURCE_CERT_EXPIRE_15"), any());
        verify(alertApi).raise(eq("P1"), eq("SOURCE_CERT_EXPIRE_30"), any());
    }

    @Test
    void t32SuspendsExpiredSourceAndSkipsDuplicates() {
        SourceRepository sources = mock(SourceRepository.class);
        SourceCredentialRepository credentials = mock(SourceCredentialRepository.class);
        SourceParamRepository params = mock(SourceParamRepository.class);
        when(credentials.selectList(any())).thenReturn(List.of(
                credential("S1", LocalDateTime.now().minusDays(1))));
        when(params.selectList(any())).thenReturn(List.of());
        when(sources.selectOne(any())).thenReturn(source("S1", "EFFECTIVE", null, 0));
        AlertApi alertApi = mock(AlertApi.class);
        when(alertApi.existsOpen(any(), any())).thenReturn(true);

        var result = new CredentialExpiryAlertJobExecutor(sources, credentials, params,
                provider(alertApi)).execute(0);

        assertThat(result.message()).contains("suspended=1");
        verify(sources).updateById(any(SourcePO.class));
        verify(alertApi, never()).raise(any(), any(), any());
    }

    @Test
    void t32UsesEarliestExpiryPerSource() {
        SourceRepository sources = mock(SourceRepository.class);
        SourceCredentialRepository credentials = mock(SourceCredentialRepository.class);
        SourceParamRepository params = mock(SourceParamRepository.class);
        when(credentials.selectList(any())).thenReturn(List.of(
                credential("S1", LocalDateTime.now().plusDays(25))));
        when(params.selectList(any())).thenReturn(List.of(
                param("S1", LocalDateTime.now().plusDays(6))));
        when(sources.selectOne(any())).thenReturn(null);
        AlertApi alertApi = mock(AlertApi.class);
        when(alertApi.existsOpen(any(), any())).thenReturn(false);

        new CredentialExpiryAlertJobExecutor(sources, credentials, params,
                provider(alertApi)).execute(0);

        verify(alertApi).raise(eq("P1"), eq("SOURCE_CERT_EXPIRE_7"), any());
        verify(alertApi, never()).raise(eq("P1"), eq("SOURCE_CERT_EXPIRE_30"), any());
    }
}
