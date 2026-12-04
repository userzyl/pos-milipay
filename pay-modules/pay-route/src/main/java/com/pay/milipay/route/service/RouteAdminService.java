package com.pay.milipay.route.service;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.pay.milipay.route.entity.DegradeSwitchPO;
import com.pay.milipay.route.entity.RouteRulePO;
import com.pay.milipay.route.entity.RouteWeightPO;
import com.pay.milipay.route.mapper.DegradeSwitchMapper;
import com.pay.milipay.route.mapper.RouteRuleMapper;
import com.pay.milipay.route.mapper.RouteWeightMapper;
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
public class RouteAdminService {

    private final RouteRuleMapper ruleMapper;
    private final RouteWeightMapper weightMapper;
    private final DegradeSwitchMapper degradeMapper;

    public RouteAdminService(RouteRuleMapper ruleMapper, RouteWeightMapper weightMapper,
                             DegradeSwitchMapper degradeMapper) {
        this.ruleMapper = ruleMapper;
        this.weightMapper = weightMapper;
        this.degradeMapper = degradeMapper;
    }

    public List<RouteRulePO> rules() {
        return ruleMapper.selectList(new QueryWrapper<RouteRulePO>().orderByAsc("priority", "id"));
    }

    public void saveRule(RouteRulePO rule) {
        if (rule.id == null) ruleMapper.insert(rule); else ruleMapper.updateById(rule);
    }

    public List<RouteWeightPO> weights() {
        return weightMapper.selectList(new QueryWrapper<RouteWeightPO>().orderByAsc("source_no"));
    }

    public void saveWeight(RouteWeightPO weight) {
        if (weight.id == null) weightMapper.insert(weight); else weightMapper.updateById(weight);
    }

    public List<DegradeSwitchPO> degrades() {
        return degradeMapper.selectList(new QueryWrapper<DegradeSwitchPO>()
                .isNull("recovered_at").orderByDesc("triggered_at"));
    }

    public void triggerDegrade(DegradeSwitchPO degrade) {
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
