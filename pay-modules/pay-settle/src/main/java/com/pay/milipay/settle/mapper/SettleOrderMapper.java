package com.pay.milipay.settle.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.pay.milipay.settle.entity.SettleOrderPO;
import org.apache.ibatis.annotations.Mapper;

/** SettleOrder Mapper（结算域平台库）。 */
@Mapper
public interface SettleOrderMapper extends BaseMapper<SettleOrderPO> {
}
