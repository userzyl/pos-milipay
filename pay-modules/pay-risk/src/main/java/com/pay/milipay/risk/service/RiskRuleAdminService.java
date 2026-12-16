package com.pay.milipay.risk.service;

import com.pay.milipay.risk.repository.model.RiskRulePO;
import java.time.LocalDateTime;
import java.util.List;

public interface RiskRuleAdminService {

    /** 发布草稿。ruleNo 为空时生成；ruleVersion 由服务端递增，不接受调用方指定。 */
    public record RuleDraft(String ruleNo, String ruleType, String dimension, String conditionJson,
                            String action, Integer priority, LocalDateTime effectiveFrom) {
    }
    public RiskRulePO publish(RuleDraft draft);
    public RiskRulePO rollback(String ruleNo, String targetVersion);
    public void disable(String ruleNo);
    record RuleOptionView(String ruleNo, String ruleType, String status, String ruleVersion) {
    }
    public List<RiskRulePO> list();
    public List<RuleOptionView> ruleOptions();
    public RiskRulePO detail(String ruleNo);
}
