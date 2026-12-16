package com.pay.milipay.settle.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.pay.milipay.settle.repository.model.PayoutOrderPO;
import org.apache.ibatis.annotations.Mapper;

/** PayoutOrder Mapper（结算域平台库）。 */
@Mapper
public interface PayoutOrderMapper extends BaseMapper<PayoutOrderPO> {
}
