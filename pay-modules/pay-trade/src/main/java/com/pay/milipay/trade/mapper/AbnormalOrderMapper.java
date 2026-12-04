package com.pay.milipay.trade.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.pay.milipay.trade.entity.AbnormalOrderPO;
import org.apache.ibatis.annotations.Mapper;

/** AbnormalOrder Mapper（交易域平台库）。 */
@Mapper
public interface AbnormalOrderMapper extends BaseMapper<AbnormalOrderPO> {
}
