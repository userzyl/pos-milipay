package com.pay.milipay.trade.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.pay.milipay.trade.repository.model.AbnormalOrderPO;
import org.apache.ibatis.annotations.Mapper;

/** AbnormalOrder Mapper（交易域平台库）。 */
@Mapper
public interface AbnormalOrderMapper extends BaseMapper<AbnormalOrderPO> {

    /** F04：系统退款前查异常单是否处于 REFUND_PENDING（SQL 见 mapper/trade/AbnormalOrderMapper.xml）。 */
    AbnormalOrderPO selectPendingRefund(
            @org.apache.ibatis.annotations.Param("tenantId") String tenantId,
            @org.apache.ibatis.annotations.Param("payNo") String payNo);
}
