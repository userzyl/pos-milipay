package com.pay.milipay.reverse.repository;

import com.pay.milipay.reverse.repository.BaseRepository;
import com.pay.milipay.reverse.repository.model.RefundOrderPO;
import java.util.List;

public interface RefundOrderRepository extends BaseRepository<RefundOrderPO> {

    /** F13：按租户锁定支付单下退款行。 */
    List<RefundOrderPO> selectForUpdateByPayNo(String tenantId, String payNo);

    /** F13：按租户取退款单。 */
    RefundOrderPO selectByRefundNo(String tenantId, String refundNo);

    /** F13：按租户汇总已占用退款金额（分）。 */
    long sumOccupiedByPayNo(String tenantId, String payNo);
}
