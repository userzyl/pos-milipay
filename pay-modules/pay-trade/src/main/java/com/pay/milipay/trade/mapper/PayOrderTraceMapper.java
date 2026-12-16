package com.pay.milipay.trade.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.pay.milipay.trade.repository.model.PayOrderTracePO;
import org.apache.ibatis.annotations.Mapper;

/** PayOrderTrace Mapper（交易域平台库）。 */
@Mapper
public interface PayOrderTraceMapper extends BaseMapper<PayOrderTracePO> {
}
