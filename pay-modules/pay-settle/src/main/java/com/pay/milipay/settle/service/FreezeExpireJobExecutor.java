package com.pay.milipay.settle.service;

import com.pay.milipay.common.error.BizException;
import com.pay.milipay.contracts.govern.AlertApi;
import com.pay.milipay.settle.repository.AccountFlowRepository;
import com.pay.milipay.settle.repository.AccountRepository;
import com.pay.milipay.settle.repository.PayoutOrderRepository;
import com.pay.milipay.settle.repository.Query;
import com.pay.milipay.settle.repository.model.AccountFlowPO;
import com.pay.milipay.settle.repository.model.AccountPO;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/**
 * T-FREEZE-EXPIRE 冻结到期巡检执行器（V105 / §10.1 冻结必须有到期时间）：
 * 扫描 {@code account_flow.freeze_expires_at} 到期的冻结流水 → 经 {@link AccountFreezeService#release}
 * 解冻回 available（幂等凭证 {@code ref_no=FZ-REL:{flowId}}）+ 告警。
 *
 * <p>保护与告警口径：已存在 FZ-REL 释放流水的到期冻结直接跳过（幂等）；结算冻结仍被
 * 在途划付单（DRAFT/REVIEWED/SUBMITTED）占用时暂缓释放（held）；释放受阻（冻结余额已被
 * 消耗等）记 failed 并落 P1 告警 FREEZE_EXPIRE_BLOCKED；成功释放汇总落 P2 告警
 * FREEZE_EXPIRE_RELEASED（同规则同对象幂等，不刷屏）。</p>
 */
@Component
@ConditionalOnProperty(prefix = "pay.settle", name = "enabled", havingValue = "true")
public class FreezeExpireJobExecutor implements com.pay.milipay.contracts.govern.JobExecutor {

    private static final Logger log = LoggerFactory.getLogger(FreezeExpireJobExecutor.class);

    /** 成功释放的汇总告警（P2）。 */
    public static final String RULE_RELEASED = "FREEZE_EXPIRE_RELEASED";
    /** 释放受阻告警（P1，需要人工处置）。 */
    public static final String RULE_BLOCKED = "FREEZE_EXPIRE_BLOCKED";

    private final AccountFlowRepository flowMapper;
    private final AccountRepository accountMapper;
    private final AccountFreezeService freezeService;
    private final ObjectProvider<PayoutOrderRepository> payoutMapperProvider;
    private final ObjectProvider<AlertApi> alertApiProvider;

    public FreezeExpireJobExecutor(AccountFlowRepository flowMapper, AccountRepository accountMapper,
                                   AccountFreezeService freezeService,
                                   ObjectProvider<PayoutOrderRepository> payoutMapperProvider,
                                   ObjectProvider<AlertApi> alertApiProvider) {
        this.flowMapper = flowMapper;
        this.accountMapper = accountMapper;
        this.freezeService = freezeService;
        this.payoutMapperProvider = payoutMapperProvider;
        this.alertApiProvider = alertApiProvider;
    }

    @Override
    public String jobCode() {
        return "T-FREEZE-EXPIRE";
    }

    @Override
    public Result execute(Integer shardNo) {
        LocalDateTime now = LocalDateTime.now();
        List<AccountFlowPO> flows = flowMapper.selectList(new Query<AccountFlowPO>()
                .eq("biz_type", "REFUND_FREEZE")
                .isNotNull("freeze_expires_at")
                .le("freeze_expires_at", now));
        int released = 0;
        int held = 0;
        int failed = 0;
        for (AccountFlowPO flow : flows) {
            String relRef = relRef(flow);
            try {
                if (alreadyReleased(flow, relRef)) {
                    continue;
                }
                if (payoutHoldsFreeze(flow)) {
                    held++;
                    continue;
                }
                AccountPO account = accountMapper.selectOne(new Query<AccountPO>()
                        .eq("account_no", flow.accountNo).last("LIMIT 1"));
                if (account == null) {
                    failed++;
                    raiseBlocked(flow, "账户不存在");
                    continue;
                }
                freezeService.release(flow.tenantId, account.ownerNo, flow.amount == null ? 0L : flow.amount, relRef);
                released++;
            } catch (BizException e) {
                failed++;
                raiseBlocked(flow, e.getMessage());
            } catch (RuntimeException e) {
                failed++;
                log.warn("freeze expire release error flowNo={} err={}", flow.flowNo, e.toString());
            }
        }
        raiseSummary(released);
        String message = "released=" + released + " held=" + held + " failed=" + failed;
        log.info("freeze expire scan done, {}", message);
        return new Result(failed == 0, released + held, failed, message);
    }

    static String relRef(AccountFlowPO flow) {
        return "FZ-REL:" + flow.id;
    }

    private boolean alreadyReleased(AccountFlowPO flow, String relRef) {
        Long count = flowMapper.selectCount(new Query<AccountFlowPO>()
                .eq("tenant_id", flow.tenantId)
                .eq("biz_type", "REFUND_RELEASE")
                .eq("ref_no", relRef));
        return count != null && count > 0;
    }

    /** 结算冻结仍被在途划付占用时暂缓释放（settle_no = 冻结流水的 ref_no）。 */
    private boolean payoutHoldsFreeze(AccountFlowPO flow) {
        PayoutOrderRepository payoutMapper = payoutMapperProvider == null ? null : payoutMapperProvider.getIfAvailable();
        if (payoutMapper == null) {
            return false;
        }
        Long count = payoutMapper.selectCount(new Query<com.pay.milipay.settle.repository.model.PayoutOrderPO>()
                .eq("tenant_id", flow.tenantId)
                .eq("settle_no", flow.refNo)
                .in("status", List.of("DRAFT", "REVIEWED", "SUBMITTED")));
        return count != null && count > 0;
    }

    private void raiseBlocked(AccountFlowPO flow, String reason) {
        log.warn("freeze expire release blocked flowNo={} refNo={} reason={}", flow.flowNo, flow.refNo, reason);
        AlertApi alertApi = alertApiProvider == null ? null : alertApiProvider.getIfAvailable();
        if (alertApi == null) {
            return;
        }
        if (alertApi.existsOpen(RULE_BLOCKED, flow.flowNo)) {
            return;
        }
        alertApi.raise(AlertApi.LEVEL_P1, RULE_BLOCKED, flow.flowNo);
    }

    private void raiseSummary(int released) {
        if (released <= 0) {
            return;
        }
        AlertApi alertApi = alertApiProvider == null ? null : alertApiProvider.getIfAvailable();
        if (alertApi == null) {
            return;
        }
        String objectRef = "T-FREEZE-EXPIRE@" + LocalDate.now();
        if (alertApi.existsOpen(RULE_RELEASED, objectRef)) {
            return;
        }
        alertApi.raise(AlertApi.LEVEL_P2, RULE_RELEASED, objectRef);
    }
}
