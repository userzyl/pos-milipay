package com.pay.milipay.reverse.repository.impl;

import com.pay.milipay.reverse.repository.RefundOrderRepository;
import com.pay.milipay.reverse.repository.model.RefundOrderPO;
import com.pay.milipay.reverse.mapper.RefundOrderMapper;
import com.pay.milipay.reverse.repository.impl.AbstractRepository;
import java.util.List;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Repository;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;

@Repository
@ConditionalOnProperty(prefix = "pay.reverse", name = "enabled", havingValue = "true")
public class RefundOrderRepositoryImpl extends AbstractRepository<RefundOrderPO, RefundOrderMapper> implements RefundOrderRepository {

    private final RefundOrderMapper refundOrderMapper;

    public RefundOrderRepositoryImpl(RefundOrderMapper mapper) {
        super(mapper);
        this.refundOrderMapper = mapper;
    }

    @Override
    public List<RefundOrderPO> selectForUpdateByPayNo(String tenantId, String payNo) {
        return refundOrderMapper.selectForUpdateByPayNo(tenantId, payNo);
    }

    @Override
    public RefundOrderPO selectByRefundNo(String tenantId, String refundNo) {
        return refundOrderMapper.selectByRefundNo(tenantId, refundNo);
    }

    @Override
    public long sumOccupiedByPayNo(String tenantId, String payNo) {
        Long sum = refundOrderMapper.sumOccupiedByPayNo(tenantId, payNo);
        return sum == null ? 0L : sum;
    }
}
