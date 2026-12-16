package com.pay.milipay.settle.repository.impl;

import com.pay.milipay.settle.repository.VoucherRepository;
import com.pay.milipay.settle.repository.model.VoucherPO;
import com.pay.milipay.settle.mapper.VoucherMapper;
import com.pay.milipay.settle.repository.impl.AbstractRepository;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Repository;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;

@Repository
@ConditionalOnProperty(prefix = "pay.settle", name = "enabled", havingValue = "true")
public class VoucherRepositoryImpl extends AbstractRepository<VoucherPO, VoucherMapper> implements VoucherRepository {

    public VoucherRepositoryImpl(VoucherMapper mapper) {
        super(mapper);
    }
}
