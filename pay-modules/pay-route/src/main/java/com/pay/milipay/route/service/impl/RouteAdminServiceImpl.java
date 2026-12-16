package com.pay.milipay.route.service.impl;

import com.pay.milipay.route.repository.Query;
import com.pay.milipay.route.service.*;
import com.pay.milipay.route.repository.model.DegradeSwitchPO;
import com.pay.milipay.route.repository.model.RouteRulePO;
import com.pay.milipay.route.repository.model.RouteWeightPO;
import com.pay.milipay.route.repository.DegradeSwitchRepository;
import com.pay.milipay.route.repository.RouteRuleRepository;
import com.pay.milipay.route.repository.RouteWeightRepository;
import java.time.LocalDateTime;
import java.util.List;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

/**
 * 路由配置管理：规则、权重、降级开关。规则/权重变更不重算历史决策；
 * 降级恢复只写 recovered_at，不删除历史，保证可追溯。
 */
@Service
@ConditionalOnProperty(prefix = "pay.route", name = "enabled", havingValue = "true")
public class RouteAdminServiceImpl implements RouteAdminService {

    private final RouteRuleRepository ruleMapper;
    private final RouteWeightRepository weightMapper;
    private final DegradeSwitchRepository degradeMapper;

    public RouteAdminServiceImpl(RouteRuleRepository ruleMapper, RouteWeightRepository weightMapper,
                             DegradeSwitchRepository degradeMapper) {
        this.ruleMapper = ruleMapper;
        this.weightMapper = weightMapper;
        this.degradeMapper = degradeMapper;
    }

    public List<RouteRulePO> rules() {
        return ruleMapper.selectList(new Query<RouteRulePO>().orderByAsc("priority", "id"));
    }

    @Override
    public List<RuleOptionView> ruleOptions() {
        return rules().stream().map(r -> new RuleOptionView(r.ruleNo, r.ruleName, r.status,
                r.version)).toList();
    }    /** 规则详情：同一 rule_no 多版本时取最新版本。 */
    public RouteRulePO rule(String ruleNo) {
        RouteRulePO rule = ruleMapper.selectOne(new Query<RouteRulePO>()
                .eq("rule_no", ruleNo).orderByDesc("id").last("LIMIT 1"));
        if (rule == null) {
            throw new com.pay.milipay.common.error.BizException(
                    com.pay.milipay.common.error.CommonErrorCode.RESOURCE_NOT_FOUND);
        }
        return rule;
    }

    /** 规则上下线：只允许草稿/生效/失效三态，未知状态拒绝。 */
    public RouteRulePO changeStatus(String ruleNo, String status) {
        if (!List.of("DRAFT", "EFFECTIVE", "EXPIRED").contains(status)) {
            throw new com.pay.milipay.common.error.BizException(
                    com.pay.milipay.common.error.CommonErrorCode.ILLEGAL_STATE_TRANSITION,
                    "路由规则状态非法: " + status);
        }
        RouteRulePO rule = rule(ruleNo);
        rule.status = status;
        ruleMapper.updateById(rule);
        return rule;
    }

    /**
     * S02（规则版本化）：保存规则一律"写入新版本"，不再原地 updateById——
     * 同 rule_no 新行 version 递增（V{n+1}）、effective_from=now；
     * 新行生效（EFFECTIVE）时旧行置失效（EXPIRED），决策侧按 effective_from<=now 取最新生效行。
     * 请求里的 id/version/effectiveFrom 仅兼容旧 DTO，不再参与写入。
     */
    public void saveRule(RuleCommand command) {
        if (command == null || command.ruleNo() == null || command.ruleNo().isBlank()) {
            throw new com.pay.milipay.common.error.BizException(
                    com.pay.milipay.common.error.CommonErrorCode.PARAM_MISSING, "规则编号必填");
        }
        String status = command.status() == null ? "EFFECTIVE" : command.status();
        RouteRulePO latest = ruleMapper.selectOne(new Query<RouteRulePO>()
                .eq("rule_no", command.ruleNo()).orderByDesc("id").last("LIMIT 1"));
        RouteRulePO row = new RouteRulePO();
        row.ruleNo = command.ruleNo();
        row.ruleName = command.ruleName();
        row.priority = command.priority();
        row.sceneCode = command.sceneCode();
        row.categoryCode = command.categoryCode();
        row.amountMin = command.amountMin();
        row.amountMax = command.amountMax();
        row.regionCode = command.regionCode();
        row.targetJson = command.targetJson();
        row.version = nextVersion(latest == null ? null : latest.version);
        row.effectiveFrom = LocalDateTime.now();
        row.status = status;
        ruleMapper.insert(row);
        if (latest != null && "EFFECTIVE".equals(status)) {
            // 旧行置失效：只翻 status，不改历史配置内容（B-8.4-01：变更不影响历史决策）
            latest.status = "EXPIRED";
            ruleMapper.updateById(latest);
        }
    }

    public List<RouteWeightPO> weights() {
        return weightMapper.selectList(new Query<RouteWeightPO>().orderByAsc("source_no"));
    }

    /**
     * S02（权重版本化）：同 saveRule——同 source_no 新行 version 递增、effective_from=now，
     * 新行生效时旧行置失效；不再原地 updateById。权重 1–100 校验保持不变（裁决 7）。
     */
    public void saveWeight(WeightCommand command) {
        // S02 / 裁决 7：权重只允许 1–100；未配置权重的号源不参与路由（WEIGHT_ZERO）
        if (command == null || command.sourceNo() == null || command.sourceNo().isBlank()
                || command.weight() == null || command.weight() < 1 || command.weight() > 100) {
            throw new com.pay.milipay.common.error.BizException(
                    com.pay.milipay.common.error.CommonErrorCode.PARAM_MISSING,
                    "号源必填，权重必须在 1–100");
        }
        String status = command.status() == null ? "EFFECTIVE" : command.status();
        RouteWeightPO latest = weightMapper.selectOne(new Query<RouteWeightPO>()
                .eq("source_no", command.sourceNo()).orderByDesc("id").last("LIMIT 1"));
        RouteWeightPO weight = new RouteWeightPO();
        weight.sourceNo = command.sourceNo();
        weight.weight = command.weight();
        weight.version = nextVersion(latest == null ? null : latest.version);
        weight.effectiveFrom = LocalDateTime.now();
        weight.status = status;
        weightMapper.insert(weight);
        if (latest != null && "EFFECTIVE".equals(status)) {
            latest.status = "EXPIRED";
            weightMapper.updateById(latest);
        }
    }

    /**
     * S02：版本号统一为 V{n}。从既有最新版本的尾缀数字递增；
     * 无既有版本或尾缀不可解析时从 V1 起（uk_1 唯一键冲突由库兜底）。
     */
    private static String nextVersion(String previous) {
        int next = 1;
        if (previous != null) {
            java.util.regex.Matcher matcher = java.util.regex.Pattern
                    .compile("(\\d+)\\s*$").matcher(previous);
            if (matcher.find()) {
                next = Integer.parseInt(matcher.group(1)) + 1;
            }
        }
        return "V" + next;
    }

    public List<DegradeSwitchPO> degrades() {
        return degradeMapper.selectList(new Query<DegradeSwitchPO>()
                .isNull("recovered_at").orderByDesc("triggered_at"));
    }

    public void triggerDegrade(DegradeCommand command) {
        DegradeSwitchPO degrade = new DegradeSwitchPO();
        degrade.id = command.id();
        degrade.switchCode = command.switchCode();
        degrade.scopeType = command.scopeType();
        degrade.scopeValue = command.scopeValue();
        degrade.level = command.level();
        degrade.reason = command.reason();
        degrade.triggeredBy = command.triggeredBy();
        degrade.autoRecover = command.autoRecover();
        if (degrade.triggeredAt == null) degrade.triggeredAt = LocalDateTime.now();
        if (degrade.triggeredBy == null) degrade.triggeredBy = "ADMIN";
        degradeMapper.insert(degrade);
    }

    public void recover(long id, String reason) {
        DegradeSwitchPO degrade = degradeMapper.selectById(id);
        if (degrade != null) {
            degrade.recoveredAt = LocalDateTime.now();
            degrade.recoverReason = reason;
            degradeMapper.updateById(degrade);
        }
    }
}
