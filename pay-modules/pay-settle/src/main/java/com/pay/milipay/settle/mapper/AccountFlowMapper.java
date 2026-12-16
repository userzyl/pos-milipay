package com.pay.milipay.settle.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.pay.milipay.settle.repository.model.AccountFlowPO;
import org.apache.ibatis.annotations.Mapper;

/** AccountFlow Mapper（结算域平台库）。 */
@Mapper
public interface AccountFlowMapper extends BaseMapper<AccountFlowPO> {
}
