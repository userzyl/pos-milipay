package com.pay.milipay.trade.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.pay.milipay.trade.entity.PayOrderTracePO;
import org.apache.ibatis.annotations.Mapper;

/** PayOrderTrace Mapper（交易域平台库）。 */
@Mapper
public interface PayOrderTraceMapper extends BaseMapper<PayOrderTracePO> {
}
