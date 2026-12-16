package com.pay.milipay.govern.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.pay.milipay.govern.repository.model.LimitPolicyPO;
import org.apache.ibatis.annotations.Mapper;

/** limit_policy 基础 CRUD；查询必须带 scope_type/scope_ref 且 status=ACTIVE。 */
@Mapper
public interface LimitPolicyMapper extends BaseMapper<LimitPolicyPO> {
}
