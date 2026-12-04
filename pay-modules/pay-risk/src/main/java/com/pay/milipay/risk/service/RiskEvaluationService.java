package com.pay.milipay.risk.service;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.pay.milipay.contracts.risk.RiskApi;
import com.pay.milipay.risk.entity.LegalHoldPO;
import com.pay.milipay.risk.entity.RiskHitPO;
import com.pay.milipay.risk.entity.RiskListPO;
import com.pay.milipay.risk.entity.RiskRulePO;
import com.pay.milipay.risk.mapper.LegalHoldMapper;
import com.pay.milipay.risk.mapper.RiskHitMapper;
import com.pay.milipay.risk.mapper.RiskListMapper;
import com.pay.milipay.risk.mapper.RiskRuleMapper;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Executor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

/**
 * 风控同步判定服务（P2-05）。
 *
 * <p>从平台库加载生效规则与名单，交给 {@link RiskRuleEngine} 判定，并把每条命中写入
 * {@code risk_hit}（含规则版本）。判定整体有超时预算：超时、线程中断、依赖异常一律
 * fail-closed 返回 REJECT + reason=RISK_UNAVAILABLE，绝不返回 PASS。</p>
 *
 * <p>命中记录写失败只记日志、不回滚判定结论：漏写一条审计比放行一笔可疑交易风险更低，
 * 但会在 P2-14 契约收口时纳入指标告警。</p>
 */
@Service
@ConditionalOnProperty(prefix = "pay.risk", name = "enabled", havingValue = "true")
public class RiskEvaluationService implements RiskApi {

    private static final Logger log = LoggerFactory.getLogger(RiskEvaluationService.class);

    private final RiskRuleMapper ruleMapper;
    private final RiskListMapper listMapper;
    private final RiskHitMapper hitMapper;
    private final LegalHoldMapper legalHoldMapper;
    private final RiskRuleEngine engine;
    private final Executor executor;
    private final long timeoutMs;

    @org.springframework.beans.factory.annotation.Autowired
    public RiskEvaluationService(RiskRuleMapper ruleMapper, RiskListMapper listMapper,
                                 RiskHitMapper hitMapper, LegalHoldMapper legalHoldMapper,
                                 ObjectMapper objectMapper,
                                 @Qualifier("riskEvaluationExecutor") Executor executor,
                                 @Value("${pay.risk.eval-timeout-ms:80}") long timeoutMs) {
        this(ruleMapper, listMapper, hitMapper, legalHoldMapper,
                new RiskRuleEngine(objectMapper), executor, timeoutMs);
    }

    /** 测试入口：可注入伪引擎与直执行器，验证超时/故障的 fail-closed。 */
    RiskEvaluationService(RiskRuleMapper ruleMapper, RiskListMapper listMapper,
                          RiskHitMapper hitMapper, LegalHoldMapper legalHoldMapper,
                          RiskRuleEngine engine, Executor executor, long timeoutMs) {
        this.ruleMapper = ruleMapper;
        this.listMapper = listMapper;
        this.hitMapper = hitMapper;
        this.legalHoldMapper = legalHoldMapper;
        this.engine = engine;
        this.executor = executor;
        this.timeoutMs = timeoutMs;
    }

    @Override
    public RiskDecision evaluate(RiskRequest request) {
        if (request == null || request.tenantId() == null || request.tenantId().isBlank()) {
            return RiskDecision.reject(List.of(), "NO_TENANT");
        }
        try {
            return CompletableFuture.supplyAsync(() -> doEvaluate(request), executor)
                    .get(timeoutMs, TimeUnit.MILLISECONDS);
        } catch (TimeoutException e) {
            log.warn("risk evaluation timeout tenant={} timeoutMs={}", request.tenantId(), timeoutMs);
            return RiskDecision.reject(List.of(), "RISK_UNAVAILABLE");
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return RiskDecision.reject(List.of(), "RISK_UNAVAILABLE");
        } catch (ExecutionException e) {
            log.error("risk evaluation failed tenant={}", request.tenantId(), e.getCause());
            return RiskDecision.reject(List.of(), "RISK_UNAVAILABLE");
        } catch (RuntimeException e) {
            log.error("risk evaluation rejected tenant={}", request.tenantId(), e);
            return RiskDecision.reject(List.of(), "RISK_UNAVAILABLE");
        }
    }

    private RiskDecision doEvaluate(RiskRequest request) {
        LocalDateTime now = LocalDateTime.now();

        List<RiskRuleEngine.RuleView> rules = ruleMapper.selectList(new QueryWrapper<RiskRulePO>()
                        .eq("status", "EFFECTIVE")
                        .le("effective_from", now)
                        .orderByAsc("priority"))
                .stream()
                .map(r -> new RiskRuleEngine.RuleView(r.ruleNo, r.ruleVersion, r.dimension,
                        r.conditionJson, r.action, r.priority, r.effectiveFrom, r.status))
                .toList();

        List<RiskRuleEngine.ListView> lists = listMapper.selectList(new QueryWrapper<RiskListPO>()
                        .eq("status", "ACTIVE")
                        .and(w -> w.eq("scope", "PLATFORM").or().eq("tenant_id", request.tenantId()))
                        .and(w -> w.isNull("expire_at").or().gt("expire_at", now)))
                .stream()
                .map(l -> new RiskRuleEngine.ListView(l.listNo, l.listType, l.objectType,
                        l.objectHash, l.scope, l.tenantId, l.effectiveFrom, l.expireAt, l.status))
                .toList();

        RiskRuleEngine.Evaluation evaluation = engine.evaluate(request, rules, lists, now);
        recordHits(request, evaluation.hits(), now);
        return new RiskDecision(evaluation.decision(), evaluation.hits(), "OK");
    }

    /**
     * 命中落库。每条命中必须带规则版本（01/19 §4）；写失败只告警，不影响判定结论。
     */
    private void recordHits(RiskRequest request, List<Hit> hits, LocalDateTime now) {
        for (Hit hit : hits) {
            try {
                RiskHitPO po = new RiskHitPO();
                po.hitNo = "RH" + System.currentTimeMillis()
                        + UUID.randomUUID().toString().substring(0, 6);
                po.payNo = request.payNo();
                po.tenantId = request.tenantId();
                po.ruleNo = hit.ruleNo();
                po.ruleVersion = hit.ruleVersion();
                po.hitValue = truncate(hit.hitValue(), 128);
                po.actionTaken = hit.action();
                po.released = 0;
                po.hitAt = now;
                hitMapper.insert(po);
            } catch (RuntimeException e) {
                log.warn("risk hit persist failed tenant={} rule={}", request.tenantId(), hit.ruleNo(), e);
            }
        }
    }

    @Override
    public boolean underLegalHold(String tenantId, String scopeType, String scopeRef) {
        if (tenantId == null || tenantId.isBlank() || scopeType == null || scopeType.isBlank()
                || scopeRef == null || scopeRef.isBlank()) {
            // 参数不全时按“存在保全”处理：宁可阻断也不能让归档/销毁链路在未知状态下继续
            return true;
        }
        try {
            Long exact = legalHoldMapper.selectCount(new QueryWrapper<LegalHoldPO>()
                    .eq("status", "ACTIVE")
                    .eq("tenant_id", tenantId)
                    .eq("scope_type", scopeType)
                    .eq("scope_ref", scopeRef));
            if (exact != null && exact > 0) {
                return true;
            }
            Long tenantWide = legalHoldMapper.selectCount(new QueryWrapper<LegalHoldPO>()
                    .eq("status", "ACTIVE")
                    .eq("tenant_id", tenantId)
                    .eq("scope_type", "TENANT")
                    .eq("scope_ref", tenantId));
            return tenantWide != null && tenantWide > 0;
        } catch (RuntimeException e) {
            log.error("legal hold check failed tenant={}", tenantId, e);
            // 查询失败同样 fail-closed，避免保全数据不可读时继续销毁
            return true;
        }
    }

    private static String truncate(String value, int max) {
        if (value == null) {
            return null;
        }
        return value.length() <= max ? value : value.substring(0, max);
    }
}
