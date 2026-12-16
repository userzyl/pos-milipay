package com.pay.milipay.risk.service;

import com.pay.milipay.risk.service.impl.RiskEvaluationServiceImpl;
import com.pay.milipay.risk.domain.policy.RiskRuleEngine;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.pay.milipay.contracts.risk.RiskApi;
import com.pay.milipay.contracts.risk.RiskApi.RiskRequest;
import com.pay.milipay.risk.repository.model.LegalHoldPO;
import com.pay.milipay.risk.repository.model.RiskHitPO;
import com.pay.milipay.risk.repository.model.RiskListPO;
import com.pay.milipay.risk.repository.model.RiskRulePO;
import com.pay.milipay.risk.repository.LegalHoldRepository;
import com.pay.milipay.risk.repository.RiskHitRepository;
import com.pay.milipay.risk.repository.RiskListRepository;
import com.pay.milipay.risk.repository.RiskRuleRepository;
import java.time.LocalDateTime;
import java.util.List;
import java.util.concurrent.Executor;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class RiskEvaluationServiceTest {

    @Mock
    private RiskRuleRepository ruleMapper;
    @Mock
    private RiskListRepository listMapper;
    @Mock
    private RiskHitRepository hitMapper;
    @Mock
    private LegalHoldRepository legalHoldMapper;

    private final ObjectMapper objectMapper = new ObjectMapper();
    private final Executor direct = Runnable::run;
    private ExecutorService pool;

    @AfterEach
    void tearDown() {
        if (pool != null) {
            pool.shutdownNow();
        }
    }

    private RiskEvaluationService service(RiskRuleEngine engine, Executor executor, long timeoutMs) {
        return new RiskEvaluationServiceImpl(ruleMapper, listMapper, hitMapper, legalHoldMapper,
                engine, executor, timeoutMs);
    }

    private RiskRequest request() {
        return new RiskRequest("T0001", "M0001", "P0001", "NATIVE", 1000, null, null, null,
                LocalDateTime.now(), 1);
    }

    @Test
    void missing_tenant_is_rejected_without_touching_database() {
        RiskApi.RiskDecision decision = service(new RiskRuleEngine(objectMapper), direct, 100)
                .evaluate(new RiskRequest(" ", "M0001", null, null, 1, null, null, null, null, 0));

        assertThat(decision.rejected()).isTrue();
        assertThat(decision.reason()).isEqualTo("NO_TENANT");
    }

    @Test
    void timeout_fails_closed() {
        pool = Executors.newSingleThreadExecutor();
        RiskRuleEngine slow = new RiskRuleEngine(objectMapper) {
            @Override
            public Evaluation evaluate(RiskRequest request, List<RuleView> rules, List<ListView> lists,
                                       LocalDateTime now) {
                try {
                    Thread.sleep(300);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
                return new Evaluation(RiskApi.DECISION_PASS, List.of());
            }
        };

        RiskApi.RiskDecision decision = service(slow, pool, 30).evaluate(request());

        assertThat(decision.rejected()).isTrue();
        assertThat(decision.reason()).isEqualTo("RISK_UNAVAILABLE");
    }

    @Test
    void engine_failure_fails_closed() {
        RiskRuleEngine broken = new RiskRuleEngine(objectMapper) {
            @Override
            public Evaluation evaluate(RiskRequest request, List<RuleView> rules, List<ListView> lists,
                                       LocalDateTime now) {
                throw new IllegalStateException("boom");
            }
        };

        RiskApi.RiskDecision decision = service(broken, direct, 100).evaluate(request());

        assertThat(decision.rejected()).isTrue();
        assertThat(decision.reason()).isEqualTo("RISK_UNAVAILABLE");
    }

    @Test
    void hit_is_persisted_with_rule_version() {
        when(ruleMapper.selectList(any())).thenReturn(List.of(rule("R1", "v3", "BLOCK")));
        when(listMapper.selectList(any())).thenReturn(List.of());

        RiskApi.RiskDecision decision = service(new RiskRuleEngine(objectMapper), direct, 500)
                .evaluate(request());

        assertThat(decision.rejected()).isTrue();
        ArgumentCaptor<RiskHitPO> captor = ArgumentCaptor.forClass(RiskHitPO.class);
        verify(hitMapper).insert(captor.capture());
        assertThat(captor.getValue().ruleVersion).isEqualTo("v3");
        assertThat(captor.getValue().tenantId).isEqualTo("T0001");
        assertThat(captor.getValue().actionTaken).isEqualTo("BLOCK");
    }

    @Test
    void hit_persist_failure_does_not_flip_decision() {
        when(ruleMapper.selectList(any())).thenReturn(List.of(rule("R1", "v1", "BLOCK")));
        when(listMapper.selectList(any())).thenReturn(List.of());
        when(hitMapper.insert(any(RiskHitPO.class))).thenThrow(new IllegalStateException("db down"));

        RiskApi.RiskDecision decision = service(new RiskRuleEngine(objectMapper), direct, 500)
                .evaluate(request());

        assertThat(decision.rejected()).isTrue();
    }

    @Test
    void legal_hold_true_when_active_exact_hold_exists() {
        com.pay.milipay.risk.repository.model.LegalHoldPO hold = new com.pay.milipay.risk.repository.model.LegalHoldPO();
        hold.scopeType = "MCH";
        hold.scopeRef = "M0001";
        when(legalHoldMapper.selectList(any())).thenReturn(java.util.List.of(hold));

        boolean held = service(new RiskRuleEngine(objectMapper), direct, 100)
                .underLegalHold("T0001", "MCH", "M0001");

        assertThat(held).isTrue();
    }

    @Test
    void merchant_hold_blocks_order_scope_by_inheritance() {
        com.pay.milipay.risk.repository.model.LegalHoldPO hold = new com.pay.milipay.risk.repository.model.LegalHoldPO();
        hold.scopeType = "MCH";
        hold.scopeRef = "M0001";
        when(legalHoldMapper.selectList(any())).thenReturn(java.util.List.of(hold));

        boolean held = service(new RiskRuleEngine(objectMapper), direct, 100)
                .underLegalHold(new com.pay.milipay.contracts.risk.RiskApi.HoldScope(
                        "T0001", "M0001", "ACC1", "PAY1"));

        assertThat(held).isTrue();
    }

    @Test
    void account_hold_blocks_settlement_scope_by_inheritance() {
        com.pay.milipay.risk.repository.model.LegalHoldPO hold = new com.pay.milipay.risk.repository.model.LegalHoldPO();
        hold.scopeType = "ACCOUNT";
        hold.scopeRef = "ACC1";
        when(legalHoldMapper.selectList(any())).thenReturn(java.util.List.of(hold));

        boolean held = service(new RiskRuleEngine(objectMapper), direct, 100)
                .underLegalHold(new com.pay.milipay.contracts.risk.RiskApi.HoldScope(
                        "T0001", "M0001", "ACC1", null));

        assertThat(held).isTrue();
    }

    @Test
    void legal_hold_check_failure_fails_closed() {
        when(legalHoldMapper.selectList(any())).thenThrow(new IllegalStateException("db down"));

        boolean held = service(new RiskRuleEngine(objectMapper), direct, 100)
                .underLegalHold("T0001", "MCH", "M0001");

        assertThat(held).isTrue();
    }

    @Test
    void legal_hold_missing_scope_fails_closed() {
        boolean held = service(new RiskRuleEngine(objectMapper), direct, 100)
                .underLegalHold("T0001", null, null);

        assertThat(held).isTrue();
    }

    private RiskRulePO rule(String no, String version, String action) {
        RiskRulePO po = new RiskRulePO();
        po.ruleNo = no;
        po.ruleVersion = version;
        po.dimension = "AMOUNT";
        po.conditionJson = "{\"op\":\"GTE\",\"value\":100}";
        po.action = action;
        po.priority = 1;
        po.effectiveFrom = LocalDateTime.now().minusDays(1);
        po.status = "EFFECTIVE";
        return po;
    }
}
