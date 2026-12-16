package com.pay.milipay.trade.repository;

import com.pay.milipay.trade.repository.model.PayOrderPO;

/** PayOrder 仓储（单表，不含平台库）。 */
public interface PayOrderRepository extends BaseRepository<PayOrderPO> {

    /** M04：回调收敛按显式租户 + pay_no 定位。 */
    PayOrderPO selectByTenantAndPayNo(String tenantId, String payNo);

    /** M04：受控豁免，仅用于回调解密前按 pay_no 反查 tenant_id。 */
    String selectTenantIdByPayNo(String payNo);

    /** S05：同一商户订单号下已成功的支付单数。 */
    long countSuccessByOutTradeNo(String tenantId, String outTradeNo);

    /** S06：查单后回读状态。 */
    String selectStatusByPayNo(String tenantId, String payNo);

    /** S05：按商户订单号取有效单（SUCCESS 优先，其次最新尝试）。 */
    PayOrderPO selectEffectiveByTenantMchOutTradeNo(String tenantId, String mchNo,
                                                    String outTradeNo);

    /** §9.9：交易记录管理面分页查询。 */
    java.util.List<PayOrderPO> search(com.pay.milipay.trade.service.TradeSearchQuery query);

    /** §9.9：与 search 相同条件的计数。 */
    long searchCount(com.pay.milipay.trade.service.TradeSearchQuery query);
}
