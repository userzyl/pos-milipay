package com.pay.milipay.merchant.repository.impl;

import com.pay.milipay.merchant.repository.QrCodeRepository;
import com.pay.milipay.merchant.repository.model.QrCodePO;
import com.pay.milipay.merchant.mapper.QrCodeMapper;
import com.pay.milipay.merchant.repository.impl.AbstractRepository;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Repository;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;

@Repository
@ConditionalOnProperty(prefix = "pay.merchant", name = "enabled", havingValue = "true")
public class QrCodeRepositoryImpl extends AbstractRepository<QrCodePO, QrCodeMapper> implements QrCodeRepository {

    public QrCodeRepositoryImpl(QrCodeMapper mapper) {
        super(mapper);
    }
}
