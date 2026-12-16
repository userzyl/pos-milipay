package com.pay.milipay.trade.repository.impl;

import com.pay.milipay.trade.repository.PayOrderRepository;
import com.pay.milipay.trade.repository.model.PayOrderPO;
import com.pay.milipay.trade.mapper.PayOrderMapper;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Repository;

@Repository
@ConditionalOnProperty(prefix = "pay.trade", name = "enabled", havingValue = "true")
public class PayOrderRepositoryImpl extends AbstractRepository<PayOrderPO, PayOrderMapper>
        implements PayOrderRepository {

    public PayOrderRepositoryImpl(PayOrderMapper mapper) {
        super(mapper);
    }

    @Override
    public PayOrderPO selectByTenantAndPayNo(String tenantId, String payNo) {
        return mapper.selectByTenantAndPayNo(tenantId, payNo);
    }

    @Override
    public String selectTenantIdByPayNo(String payNo) {
        return mapper.selectTenantIdByPayNo(payNo);
    }

    @Override
    public long countSuccessByOutTradeNo(String tenantId, String outTradeNo) {
        return mapper.countSuccessByOutTradeNo(tenantId, outTradeNo);
    }

    @Override
    public String selectStatusByPayNo(String tenantId, String payNo) {
        return mapper.selectStatusByPayNo(tenantId, payNo);
    }

    @Override
    public PayOrderPO selectEffectiveByTenantMchOutTradeNo(String tenantId, String mchNo,
                                                           String outTradeNo) {
        return mapper.selectEffectiveByTenantMchOutTradeNo(tenantId, mchNo, outTradeNo);
    }

    @Override
    public java.util.List<PayOrderPO> search(
            com.pay.milipay.trade.service.TradeSearchQuery query) {
        return mapper.search(query);
    }

    @Override
    public long searchCount(com.pay.milipay.trade.service.TradeSearchQuery query) {
        return mapper.searchCount(query);
    }
}
