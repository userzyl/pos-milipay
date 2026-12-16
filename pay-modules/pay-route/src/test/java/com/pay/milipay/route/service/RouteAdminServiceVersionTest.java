package com.pay.milipay.route.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.pay.milipay.route.repository.DegradeSwitchRepository;
import com.pay.milipay.route.repository.RouteRuleRepository;
import com.pay.milipay.route.repository.RouteWeightRepository;
import com.pay.milipay.route.repository.model.RouteRulePO;
import com.pay.milipay.route.repository.model.RouteWeightPO;
import com.pay.milipay.route.service.impl.RouteAdminServiceImpl;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

/**
 * S02（规则/权重版本化）：saveRule/saveWeight 改为"新版本写入"——
 * 同 key 新行 version+1、effective_from=now；新行生效时旧行置失效；不再原地 updateById。
 */
class RouteAdminServiceVersionTest {

    private RouteRuleRepository ruleMapper;
    private RouteWeightRepository weightMapper;
    private RouteAdminService service;

    @BeforeEach
    void setUp() {
        ruleMapper = mock(RouteRuleRepository.class);
        weightMapper = mock(RouteWeightRepository.class);
        service = new RouteAdminServiceImpl(ruleMapper, weightMapper,
                mock(DegradeSwitchRepository.class));
    }

    private RouteAdminService.RuleCommand ruleCommand(String status) {
        return new RouteAdminService.RuleCommand(null, "R1", "规则一", 1, "NATIVE", null,
                null, null, null, "{\"sources\":[\"S1\"]}", "V9", null, status);
    }

    private RouteAdminService.WeightCommand weightCommand(Integer weight) {
        return new RouteAdminService.WeightCommand(null, "S1", weight, "V9", null, null);
    }

    @Test
    void firstSaveRuleWritesVersionOne() {
        when(ruleMapper.selectOne(any())).thenReturn(null);

        service.saveRule(ruleCommand(null));

        ArgumentCaptor<RouteRulePO> captor = ArgumentCaptor.forClass(RouteRulePO.class);
        verify(ruleMapper).insert(captor.capture());
        assertThat(captor.getValue().version).isEqualTo("V1");
        assertThat(captor.getValue().effectiveFrom).isNotNull();
        assertThat(captor.getValue().status).isEqualTo("EFFECTIVE");
        verify(ruleMapper, never()).updateById(any(RouteRulePO.class));
    }

    @Test
    void saveRuleSameKeyWritesNewVersionAndExpiresOldRow() {
        RouteRulePO latest = new RouteRulePO();
        latest.id = 7L;
        latest.ruleNo = "R1";
        latest.version = "V2";
        latest.status = "EFFECTIVE";
        when(ruleMapper.selectOne(any())).thenReturn(latest);

        service.saveRule(ruleCommand(null));

        ArgumentCaptor<RouteRulePO> inserted = ArgumentCaptor.forClass(RouteRulePO.class);
        verify(ruleMapper).insert(inserted.capture());
        assertThat(inserted.getValue().id).isNull();
        assertThat(inserted.getValue().version).isEqualTo("V3");
        assertThat(inserted.getValue().effectiveFrom).isNotNull();
        ArgumentCaptor<RouteRulePO> updated = ArgumentCaptor.forClass(RouteRulePO.class);
        verify(ruleMapper).updateById(updated.capture());
        assertThat(updated.getValue().id).isEqualTo(7L);
        assertThat(updated.getValue().status).isEqualTo("EXPIRED");
    }

    @Test
    void saveRuleDraftKeepsOldVersionEffective() {
        RouteRulePO latest = new RouteRulePO();
        latest.id = 7L;
        latest.ruleNo = "R1";
        latest.version = "V2";
        latest.status = "EFFECTIVE";
        when(ruleMapper.selectOne(any())).thenReturn(latest);

        service.saveRule(ruleCommand("DRAFT"));

        ArgumentCaptor<RouteRulePO> inserted = ArgumentCaptor.forClass(RouteRulePO.class);
        verify(ruleMapper).insert(inserted.capture());
        assertThat(inserted.getValue().status).isEqualTo("DRAFT");
        // 新版本尚未生效时不置旧行失效，避免出现"无生效版本"空窗
        verify(ruleMapper, never()).updateById(any(RouteRulePO.class));
    }

    @Test
    void firstSaveWeightWritesVersionOne() {
        when(weightMapper.selectOne(any())).thenReturn(null);

        service.saveWeight(weightCommand(80));

        ArgumentCaptor<RouteWeightPO> captor = ArgumentCaptor.forClass(RouteWeightPO.class);
        verify(weightMapper).insert(captor.capture());
        assertThat(captor.getValue().version).isEqualTo("V1");
        assertThat(captor.getValue().effectiveFrom).isNotNull();
        verify(weightMapper, never()).updateById(any(RouteWeightPO.class));
    }

    @Test
    void saveWeightSameKeyWritesNewVersionAndExpiresOldRow() {
        RouteWeightPO latest = new RouteWeightPO();
        latest.id = 3L;
        latest.sourceNo = "S1";
        latest.weight = 50;
        latest.version = "V1";
        latest.status = "EFFECTIVE";
        when(weightMapper.selectOne(any())).thenReturn(latest);

        service.saveWeight(weightCommand(80));

        ArgumentCaptor<RouteWeightPO> inserted = ArgumentCaptor.forClass(RouteWeightPO.class);
        verify(weightMapper).insert(inserted.capture());
        assertThat(inserted.getValue().version).isEqualTo("V2");
        assertThat(inserted.getValue().weight).isEqualTo(80);
        ArgumentCaptor<RouteWeightPO> updated = ArgumentCaptor.forClass(RouteWeightPO.class);
        verify(weightMapper).updateById(updated.capture());
        assertThat(updated.getValue().id).isEqualTo(3L);
        assertThat(updated.getValue().status).isEqualTo("EXPIRED");
    }
}
