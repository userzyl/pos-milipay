package com.pay.milipay.settle.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.pay.milipay.settle.repository.model.PayoutReceiptPO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

/** payout_receipt Mapper（S07）；复杂查询在 XML。 */
@Mapper
public interface PayoutReceiptMapper extends BaseMapper<PayoutReceiptPO> {

    PayoutReceiptPO selectByPayoutNo(@Param("tenantId") String tenantId,
                                     @Param("payoutNo") String payoutNo);
}
