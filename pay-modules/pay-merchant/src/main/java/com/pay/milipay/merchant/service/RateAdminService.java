package com.pay.milipay.merchant.service;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 费率与分润配置管理（§5.7 / B-06）。
 *
 * <p>调价五步（顺序不可跳）：<b>试算 → 校验 → 审批 → 生效 → 快照</b>。
 * 试算不落库、不产生版本；生效后只影响新订单，历史订单按落单时的版本快照计算。</p>
 */
public interface RateAdminService {

    /** 费率版本视图；不含成本构成（成本对服务商与商户永久隐藏，§5.7.1）。 */
    record RateView(String versionNo, String tenantId, String mchNo, int rateBp, long fixedFee,
                    Long capFee, LocalDateTime effectiveFrom, String status,
                    String confirmDocRef, String approvedBy) {
    }

    /** 试算结果：不落库；金额变化与受影响订单量供运营判断。 */
    record TrialResult(boolean ok, String violationCode, String message,
                       int merchantRateBp, String monthlyFeeDelta, long affectedOrderCount) {
    }

    /** 分润规则视图。 */
    record ProfitRuleView(String ruleNo, String spNo, int level, String baseType, int rateBp,
                          Integer capBp, String ruleVersion, LocalDateTime effectiveFrom,
                          String status) {
    }

    /** 试算入参。 */
    record TrialCommand(String tenantId, String mchNo, int targetRateBp, int costBp,
                        int spProfitBp, int platformRetainBp, Integer contractCapBp) {
    }

    /** 保存（生成 DRAFT 版本）。 */
    record SaveCommand(String tenantId, String mchNo, int rateBp, long fixedFee, Long capFee,
                       LocalDateTime effectiveFrom, String confirmDocRef, String approvedBy,
                       String operator) {
    }

    /** 批量保存：整单拒绝，不做"成功一部分"（§5.7.6）。 */
    record BatchCommand(List<SaveCommand> items, String batchReason, String opNo) {
    }

    List<RateView> listRates(String tenantId, String mchNo);

    RateView detail(String tenantId, String mchNo, String versionNo);

    /** 第 1 步：试算。不落库。 */
    TrialResult trial(TrialCommand command);

    /** 第 2 步 + 落库：校验通过后生成 DRAFT 版本，返回版本号。 */
    RateView save(SaveCommand command);

    /** 第 3 步：审批通过（只代表允许执行，不自动生效）。 */
    RateView approve(String tenantId, String mchNo, String versionNo, String approver);

    /** 第 4 步：按生效时点落 EFFECTIVE，同对象其他待生效版本置 EXPIRED 前先拒绝并存。 */
    RateView effect(String tenantId, String mchNo, String versionNo, LocalDateTime effectAt);

    /** 第 5 步：回滚 = 生成一个把值改回旧值的新版本（不删除新版本）。 */
    RateView rollback(String tenantId, String mchNo, String targetVersionNo, String operator,
                      String reason);

    /** 批量调价：任一对象校验失败整单拒绝。 */
    List<RateView> batch(BatchCommand command);

    /** 服务商自助调价：边界由服务端按成本/平台留存/合同上限/步长计算，越界直接拒绝不截断（§5.7.5）。 */
    RateView selfAdjust(String spTenantId, String mchTenantId, String mchNo, int requestedBp,
                        String operator);

    // ===== 分润规则（公司层，非号源层）=====

    List<ProfitRuleView> listProfitRules(String spTenantId, String spNo);

    ProfitRuleView saveProfitRule(String spTenantId, String spNo, int level, String baseType,
                                  int rateBp, Integer capBp, LocalDateTime effectiveFrom,
                                  String operator);

    // =====================================================================
    // §5.7 前端契约扩展（apps/op/src/api/rate.ts）
    //
    // 既有方法（listRates/save/approve/effect/rollback/batch）保持不变；
    // 以下为契约补齐：四类对象按 scope 取数、新 payload 保存、版本号驱动的
    // 生效/回滚/驳回、批量按筛选集、代理分润链保存。
    // =====================================================================

    /** 费率版本台账行（前端 RateVersion，字段 snake_case 由 Jackson 序列化）。 */
    record RateVersionItem(String versionNo, String targetType, String targetNo, String targetName,
                           String dimension, String dimensionValue, int rateBp, String rateDisplay,
                           String status, String basisNo, LocalDateTime effectiveFrom,
                           LocalDateTime effectiveTo, String submittedBy, String approvedBy,
                           String executedBy, LocalDateTime createdAt, boolean hasPending) {
    }

    /** 商户费率视图（前端 MerchantRateView）。成本构成只给平台口径。 */
    record MerchantRateItem(String mchNo, String mchName, String spNo, String spName,
                            String channelCode, String sourceNo, int rateBp, String rateDisplay,
                            int costBp, int spProfitBp, int platformKeepBp, String versionNo,
                            LocalDateTime effectiveFrom, int selfMinBp, int selfMaxBp,
                            int minCostBp, boolean hasPending) {
    }

    /** 服务商分润视图（前端 SpProfitView）。 */
    record SpProfitItem(String spNo, String spName, int profitBp, String profitDisplay,
                        String versionNo, LocalDateTime effectiveFrom, String contractNo,
                        int allocatedBp) {
    }

    /** 代理分润视图（前端 AgentProfitItem）。 */
    record AgentProfitItem(String agentNo, String agentName, String spNo, int level, int profitBp,
                           String profitDisplay, String parentAgentNo, String kind,
                           String rewardRule) {
    }

    /** 提交回执（前端 RateSubmitResult；effective_from 用于生效回执展示）。 */
    record RateSubmitView(String versionNo, String status, String approvalNo, String notice,
                          LocalDateTime effectiveFrom) {
    }

    /** 回滚回执：新版本号 + 被回滚的原版本（前端要能区分两者）。 */
    record RateRollbackView(String versionNo, String rollbackFrom, String status) {
    }

    /** 代理分润链保存回执。 */
    record AgentProfitSaveView(boolean saved, int allocatedBp, int remainBp) {
    }

    /** 批量调价逐条失败原因。 */
    record BatchRejection(String mchNo, String reason) {
    }

    /** 批量调价回执：整单拒绝时 accepted=0，rejected 非空。 */
    record RateBatchView(String approvalNo, int total, int accepted,
                         List<BatchRejection> rejected, boolean allOrNothing) {
    }

    /** 新契约保存入参（target_type=MERCHANT/SP_PROFIT/CHANNEL_COST）。 */
    record ContractSaveCommand(String targetType, String targetNo, int targetRateBp,
                               String dimension, String dimensionValue, String basisNo,
                               String effectiveTime, boolean urgent, String urgentReason,
                               String confirmBy, String secondConfirmBy, String operator) {
    }

    /** 代理分润链单条。 */
    record AgentProfitInput(String agentNo, int profitBp) {
    }

    /** 代理分润链保存入参。 */
    record AgentProfitSaveCommand(String spNo, List<AgentProfitInput> rules, String operator) {
    }

    /** 版本台账（scope=VERSION）。 */
    List<RateVersionItem> listVersionItems(String status, String keyword, String targetType);

    /** 商户费率（scope=MERCHANT）。 */
    List<MerchantRateItem> listMerchantRateItems(String keyword, String spNo);

    /** 服务商分润（scope=SP_PROFIT）。 */
    List<SpProfitItem> listSpProfitItems(String keyword);

    /** 代理分润（scope=AGENT_PROFIT）。 */
    List<AgentProfitItem> listAgentProfitItems(String spNo);

    /** 按前端 payload 保存调价；紧急调价立即生效须双人确认且记录原因（§5.7.6）。 */
    RateSubmitView saveContract(ContractSaveCommand command);

    /** 保存代理分润链；逐级递减 + 合计 ≤ 服务商应得，保存即拒绝（§5.7.4）。 */
    AgentProfitSaveView saveAgentProfitChain(AgentProfitSaveCommand command);

    /** 仅按版本号生效（服务端按版本查对象）。 */
    RateSubmitView effectByVersionNo(String versionNo, String operator);

    /** 仅按版本号回滚：生成把值改回旧值的新版本，保留版本链。 */
    RateRollbackView rollbackByVersionNo(String versionNo, String reason, String operator);

    /** 审批中 → 已驳回（§5.7.2 状态机补齐），理由必填。 */
    RateView reject(String versionNo, String reason, String operator);

    /** 按筛选集批量调价：任一失败整单拒绝，不部分成功（§5.7.6）。 */
    RateBatchView batchByScope(String scope, String scopeValue, int targetRateBp, String basisNo,
                               String operator);
}
