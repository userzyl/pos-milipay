package com.pay.milipay.settle.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.pay.milipay.settle.repository.model.AccountPO;
import org.apache.ibatis.annotations.Mapper;

/** Account Mapper（结算域平台库）。 */
@Mapper
public interface AccountMapper extends BaseMapper<AccountPO> {
}
