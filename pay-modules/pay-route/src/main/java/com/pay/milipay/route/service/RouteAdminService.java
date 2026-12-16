package com.pay.milipay.route.service;

import com.pay.milipay.route.repository.model.DegradeSwitchPO;
import com.pay.milipay.route.repository.model.RouteRulePO;
import com.pay.milipay.route.repository.model.RouteWeightPO;
import java.util.List;

public interface RouteAdminService {

    record RuleCommand(Long id, String ruleNo, String ruleName, Integer priority, String sceneCode,
                       String categoryCode, Long amountMin, Long amountMax, String regionCode,
                       String targetJson, String version, java.time.LocalDateTime effectiveFrom,
                       String status) {
    }

    record WeightCommand(Long id, String sourceNo, Integer weight, String version,
                         java.time.LocalDateTime effectiveFrom, String status) {
    }

    record DegradeCommand(Long id, String switchCode, String scopeType, String scopeValue,
                          String level, String reason, String triggeredBy, Integer autoRecover) {
    }

    record RuleOptionView(String ruleNo, String ruleName, String status, String version) {
    }
    public List<RouteRulePO> rules();
    public List<RuleOptionView> ruleOptions();
    public RouteRulePO rule(String ruleNo);
    public RouteRulePO changeStatus(String ruleNo, String status);
    public void saveRule(RuleCommand rule);
    public List<RouteWeightPO> weights();
    public void saveWeight(WeightCommand weight);
    public List<DegradeSwitchPO> degrades();
    public void triggerDegrade(DegradeCommand degrade);
    public void recover(long id, String reason);
}
