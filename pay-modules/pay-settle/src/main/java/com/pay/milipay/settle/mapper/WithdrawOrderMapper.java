package com.pay.milipay.settle.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.pay.milipay.settle.repository.model.WithdrawOrderPO;
import org.apache.ibatis.annotations.Mapper;

/** WithdrawOrder Mapper（结算域平台库，V105）。 */
@Mapper
public interface WithdrawOrderMapper extends BaseMapper<WithdrawOrderPO> {
}
