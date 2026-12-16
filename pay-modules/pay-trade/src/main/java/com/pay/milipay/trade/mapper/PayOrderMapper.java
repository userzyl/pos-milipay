package com.pay.milipay.trade.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.pay.milipay.trade.repository.model.PayOrderPO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

/**
 * PayOrder Mapper（单表，不含平台库）。
 *
 * <p>M04：回调收单必须带租户谓词；只有"按全局唯一 pay_no 反查 tenant_id"走受控豁免查询，
 * SQL 里必须带 {@code callback_tenant_lookup} 标记，供 TenantSqlGuard 识别。</p>
 */
@Mapper
public interface PayOrderMapper extends BaseMapper<PayOrderPO> {

    /** 回调收敛：显式租户 + pay_no。 */
    PayOrderPO selectByTenantAndPayNo(@Param("tenantId") String tenantId,
                                      @Param("payNo") String payNo);

    /** 受控豁免：回调解密前按 pay_no 反查租户（仅返回 tenant_id）。 */
    String selectTenantIdByPayNo(@Param("payNo") String payNo);

    /** S05：同一商户订单号下已成功的支付单数（重付闸门）。 */
    long countSuccessByOutTradeNo(@Param("tenantId") String tenantId,
                                  @Param("outTradeNo") String outTradeNo);

    /** S05：按商户订单号取有效单（SUCCESS 优先，其次最新尝试）。 */
    PayOrderPO selectEffectiveByTenantMchOutTradeNo(@Param("tenantId") String tenantId,
                                                    @Param("mchNo") String mchNo,
                                                    @Param("outTradeNo") String outTradeNo);

    /** S06：查单后回读状态，避免对终态订单继续推进梯度。 */
    String selectStatusByPayNo(@Param("tenantId") String tenantId,
                               @Param("payNo") String payNo);

    /**
     * T-23：超期未终态且已超过兜底窗口的挂单（关单前必须逐笔查单）。
     * 只选 {@code expire_at < before} 且仍为 INIT/PAYING 的单，避免重复处理 T-19 已关单。
     */
    java.util.List<PayOrderPO> selectHangingExpired(@Param("before") java.time.LocalDateTime before,
                                                    @Param("limit") int limit);

    /** §9.9：交易记录管理面分页查询（条件全部走 XML 白名单）。 */
    java.util.List<PayOrderPO> search(@Param("q") com.pay.milipay.trade.service.TradeSearchQuery query);

    /** §9.9：与 search 完全相同的条件计数。 */
    long searchCount(@Param("q") com.pay.milipay.trade.service.TradeSearchQuery query);
}
