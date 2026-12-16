package com.pay.milipay.merchant.repository;

import com.pay.milipay.merchant.repository.BaseRepository;
import com.pay.milipay.merchant.repository.model.ApplymentPO;

public interface ApplymentRepository extends BaseRepository<ApplymentPO> {

    ApplymentPO selectLatestByMch(String tenantId, String mchNo);
}
