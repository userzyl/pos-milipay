package com.pay.milipay.risk.service.impl;

import com.pay.milipay.risk.repository.Query;
import com.pay.milipay.risk.domain.policy.RiskRuleEngine;
import com.pay.milipay.risk.service.*;
import com.pay.milipay.risk.repository.Update;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.pay.milipay.common.error.BizException;
import com.pay.milipay.common.error.CommonErrorCode;
import com.pay.milipay.risk.repository.model.RiskRulePO;
import com.pay.milipay.risk.repository.RiskRuleRepository;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

/**
 * 风控规则发布与回退（01/19 §2/§5.1/R8.6-10）。
 *
 * <p>规则四元组（对象/条件/动作/时效）缺一即拒绝发布；每次发布生成新版本行，旧版本保留但置
 * EXPIRED，保证历史命中可回溯。回退通过把指定版本重新置 EFFECTIVE 实现，不需要发版。</p>
 *
 * <p>规则行只增不改：除 status/effective_from 外不更新已发布内容，避免“历史命中指向的版本被改写”。</p>
 */
@Service
@ConditionalOnProperty(prefix = "pay.risk", name = "enabled", havingValue = "true")
public class RiskRuleAdminServiceImpl implements RiskRuleAdminService {

    private final RiskRuleRepository ruleMapper;
    private final ObjectMapper objectMapper;

    public RiskRuleAdminServiceImpl(RiskRuleRepository ruleMapper, ObjectMapper objectMapper) {
        this.ruleMapper = ruleMapper;
        this.objectMapper = objectMapper;
    }

    /**
     * 发布一条新版本规则。
     *
     * @param draft 草稿
     * @return 新插入的规则行
     * @throws BizException 四元组缺失/维度或动作非法/条件 JSON 不可解析
     */
    public RiskRulePO publish(RuleDraft draft) {
        if (draft == null) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        if (isBlank(draft.ruleType())) {
            // 对象：没有作用对象的规则无法解释后果
            throw new BizException(CommonErrorCode.PARAM_MISSING, "规则对象（rule_type）不能为空");
        }
        String dimension = upper(draft.dimension());
        if (dimension == null || !RiskRuleEngine.DIMENSIONS.contains(dimension)) {
            throw new BizException(CommonErrorCode.PARAM_MISSING, "维度必须是 AMOUNT/FREQ/REGION/IP/DEVICE/TIME");
        }
        String action = upper(draft.action());
        if (action == null || !RiskRuleEngine.ACTIONS.contains(action)) {
            throw new BizException(CommonErrorCode.PARAM_MISSING, "动作必须是 PASS/REVIEW/BLOCK");
        }
        validateCondition(draft.conditionJson());
        LocalDateTime effectiveFrom = draft.effectiveFrom() == null ? LocalDateTime.now() : draft.effectiveFrom();

        String ruleNo = isBlank(draft.ruleNo())
                ? "RR" + System.currentTimeMillis() + UUID.randomUUID().toString().substring(0, 4)
                : draft.ruleNo().trim();
        String ruleVersion = nextVersion(ruleNo);

        // 旧版本保留但不再生效；只更新状态，不改内容
        ruleMapper.update(null, new Update<RiskRulePO>()
                .eq("rule_no", ruleNo)
                .eq("status", "EFFECTIVE")
                .set("status", "EXPIRED"));

        RiskRulePO po = new RiskRulePO();
        po.ruleNo = ruleNo;
        po.ruleVersion = ruleVersion;
        po.ruleType = draft.ruleType().trim();
        po.dimension = dimension;
        po.conditionJson = draft.conditionJson();
        po.action = action;
        po.priority = draft.priority() == null ? 100 : draft.priority();
        po.effectiveFrom = effectiveFrom;
        po.status = "EFFECTIVE";
        ruleMapper.insert(po);
        return po;
    }

    /**
     * 一键回退到指定历史版本（R8.6-10）。目标版本立即生效，其余同规则版本置 EXPIRED。
     *
     * @param ruleNo        规则号
     * @param targetVersion 目标版本号
     * @return 回退后的规则行
     */
    public RiskRulePO rollback(String ruleNo, String targetVersion) {
        if (isBlank(ruleNo) || isBlank(targetVersion)) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        RiskRulePO target = ruleMapper.selectOne(new Query<RiskRulePO>()
                .eq("rule_no", ruleNo).eq("rule_version", targetVersion).last("LIMIT 1"));
        if (target == null) {
            throw new BizException(CommonErrorCode.RESOURCE_NOT_FOUND);
        }
        ruleMapper.update(null, new Update<RiskRulePO>()
                .eq("rule_no", ruleNo).eq("status", "EFFECTIVE").set("status", "EXPIRED"));
        ruleMapper.update(null, new Update<RiskRulePO>()
                .eq("id", target.id)
                .set("status", "EFFECTIVE")
                .set("effective_from", LocalDateTime.now()));
        return ruleMapper.selectById(target.id);
    }

    /** 停用某规则的全部生效版本（不影响历史命中）。 */
    public void disable(String ruleNo) {
        if (isBlank(ruleNo)) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        ruleMapper.update(null, new Update<RiskRulePO>()
                .eq("rule_no", ruleNo).eq("status", "EFFECTIVE").set("status", "DISABLED"));
    }

    public List<RiskRulePO> list() {
        return ruleMapper.selectList(new Query<RiskRulePO>()
                .orderByAsc("rule_no", "rule_version"));
    }

    @Override
    public List<RuleOptionView> ruleOptions() {
        return list().stream().map(r -> new RuleOptionView(r.ruleNo, r.ruleType, r.status,
                r.ruleVersion)).toList();
    }

    /** 规则详情：取该 rule_no 的最新版本。 */
    public RiskRulePO detail(String ruleNo) {
        if (isBlank(ruleNo)) throw new BizException(CommonErrorCode.PARAM_MISSING);
        RiskRulePO po = ruleMapper.selectOne(new Query<RiskRulePO>()
                .eq("rule_no", ruleNo).orderByDesc("id").last("LIMIT 1"));
        if (po == null) throw new BizException(CommonErrorCode.RESOURCE_NOT_FOUND);
        return po;
    }

    private String nextVersion(String ruleNo) {
        Long count = ruleMapper.selectCount(new Query<RiskRulePO>().eq("rule_no", ruleNo));
        return "v" + ((count == null ? 0 : count) + 1);
    }

    private void validateCondition(String conditionJson) {
        if (isBlank(conditionJson)) {
            throw new BizException(CommonErrorCode.PARAM_MISSING, "条件体不能为空");
        }
        try {
            JsonNode node = objectMapper.readTree(conditionJson);
            if (node == null || !node.isObject() || !node.hasNonNull("op") || !node.has("value")) {
                throw new BizException(CommonErrorCode.PARAM_MISSING, "条件体需包含 op 与 value");
            }
        } catch (BizException e) {
            throw e;
        } catch (Exception e) {
            throw new BizException(CommonErrorCode.PARAM_MISSING, "条件体不是合法 JSON");
        }
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }

    private static String upper(String value) {
        return value == null ? null : value.trim().toUpperCase();
    }
}
