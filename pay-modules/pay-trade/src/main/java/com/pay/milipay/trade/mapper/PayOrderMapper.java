package com.pay.milipay.trade.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.pay.milipay.trade.entity.PayOrderPO;
import org.apache.ibatis.annotations.Mapper;

/** PayOrder Mapper（交易域平台库）。 */
@Mapper
public interface PayOrderMapper extends BaseMapper<PayOrderPO> {
}
