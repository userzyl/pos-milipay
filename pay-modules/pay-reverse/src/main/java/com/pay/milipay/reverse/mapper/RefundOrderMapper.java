package com.pay.milipay.reverse.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.pay.milipay.reverse.repository.model.RefundOrderPO;
import java.util.List;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

/**
 * RefundOrder Mapper（退款单，平台库）。
 *
 * <p>F13：所有资金链路查询必须带租户谓词，禁止只按 pay_no/refund_no 跨租户读写。
 * SQL 在 {@code mapper/reverse/RefundOrderMapper.xml}。</p>
 */
@Mapper
public interface RefundOrderMapper extends BaseMapper<RefundOrderPO> {

    /** 锁定某租户某支付单下的退款行，防并发超退。 */
    List<RefundOrderPO> selectForUpdateByPayNo(@Param("tenantId") String tenantId,
                                               @Param("payNo") String payNo);

    /** 按租户 + 退款单号取单。 */
    RefundOrderPO selectByRefundNo(@Param("tenantId") String tenantId,
                                   @Param("refundNo") String refundNo);

    /** 某租户某支付单已占用（未失败/未关闭）的退款金额合计（分）。 */
    Long sumOccupiedByPayNo(@Param("tenantId") String tenantId,
                            @Param("payNo") String payNo);
}
