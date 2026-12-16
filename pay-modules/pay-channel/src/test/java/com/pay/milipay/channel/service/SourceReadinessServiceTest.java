package com.pay.milipay.channel.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.pay.milipay.channel.mapper.SourceReadinessMapper;
import com.pay.milipay.channel.repository.model.SourcePO;
import com.pay.milipay.channel.service.impl.SourceReadinessServiceImpl;
import java.util.List;
import org.junit.jupiter.api.Test;

/** M01：号源就绪自检的缺项判定。 */
class SourceReadinessServiceTest {

    private SourcePO source(String no, String channel) {
        SourcePO po = new SourcePO();
        po.sourceNo = no;
        po.channelCode = channel;
        po.status = "EFFECTIVE";
        return po;
    }

    @Test
    void reportsMissingWeightCostCredentialAndCapability() {
        SourceReadinessMapper mapper = mock(SourceReadinessMapper.class);
        when(mapper.selectEffectiveSources()).thenReturn(List.of(source("S1", "WXPAY")));
        when(mapper.countEffectiveWeight("S1")).thenReturn(0);
        when(mapper.countEffectiveCost(anyString(), anyString())).thenReturn(1);
        when(mapper.countActiveCredential("S1")).thenReturn(1);
        when(mapper.countSupportedCapability("WXPAY")).thenReturn(0);

        List<SourceReadinessService.ReadinessIssue> issues =
                new SourceReadinessServiceImpl(mapper).check();

        assertThat(issues).hasSize(1);
        assertThat(issues.get(0).sourceNo()).isEqualTo("S1");
        assertThat(issues.get(0).missing()).containsExactly("缺生效路由权重", "缺能力矩阵支持行");
    }

    @Test
    void readySourceIsNotReported() {
        SourceReadinessMapper mapper = mock(SourceReadinessMapper.class);
        when(mapper.selectEffectiveSources()).thenReturn(List.of(source("S1", "WXPAY")));
        when(mapper.countEffectiveWeight("S1")).thenReturn(1);
        when(mapper.countEffectiveCost(anyString(), anyString())).thenReturn(1);
        when(mapper.countActiveCredential("S1")).thenReturn(1);
        when(mapper.countSupportedCapability("WXPAY")).thenReturn(1);

        assertThat(new SourceReadinessServiceImpl(mapper).check()).isEmpty();
    }

    /** S01：单号源自检（创建号源返回就绪清单复用），不要求号源已 EFFECTIVE。 */
    @Test
    void checkSourceReportsSingleSourceMissing() {
        SourceReadinessMapper mapper = mock(SourceReadinessMapper.class);
        when(mapper.selectSourceByNo("S1")).thenReturn(source("S1", "WXPAY"));
        when(mapper.countEffectiveWeight("S1")).thenReturn(0);
        when(mapper.countEffectiveCost(anyString(), anyString())).thenReturn(1);
        when(mapper.countActiveCredential("S1")).thenReturn(0);
        when(mapper.countSupportedCapability("WXPAY")).thenReturn(1);

        List<SourceReadinessService.ReadinessIssue> issues =
                new SourceReadinessServiceImpl(mapper).checkSource("S1");

        assertThat(issues).hasSize(1);
        assertThat(issues.get(0).sourceNo()).isEqualTo("S1");
        assertThat(issues.get(0).missing()).containsExactly("缺生效路由权重", "缺 ACTIVE 凭证");
    }

    @Test
    void checkSourceReturnsEmptyForUnknownSource() {
        SourceReadinessMapper mapper = mock(SourceReadinessMapper.class);
        when(mapper.selectSourceByNo("NOPE")).thenReturn(null);

        assertThat(new SourceReadinessServiceImpl(mapper).checkSource("NOPE")).isEmpty();
        assertThat(new SourceReadinessServiceImpl(mapper).checkSource(" ")).isEmpty();
    }
}
