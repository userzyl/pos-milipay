package com.pay.milipay.settle.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.pay.milipay.settle.repository.model.AccountBalancePO;
import org.apache.ibatis.annotations.Mapper;

/** AccountBalance Mapper（结算域平台库）。 */
@Mapper
public interface AccountBalanceMapper extends BaseMapper<AccountBalancePO> {
}
