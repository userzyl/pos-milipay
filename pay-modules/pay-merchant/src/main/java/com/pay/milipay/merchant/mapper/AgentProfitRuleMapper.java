package com.pay.milipay.merchant.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.pay.milipay.merchant.repository.model.AgentProfitRulePO;
import org.apache.ibatis.annotations.Mapper;

/** agent_profit_rule 基础 CRUD；查询必须显式带 tenant 谓词。 */
@Mapper
public interface AgentProfitRuleMapper extends BaseMapper<AgentProfitRulePO> {
}
