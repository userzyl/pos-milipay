package com.pay.milipay.route.repository;

import com.pay.milipay.route.repository.BaseRepository;
import com.pay.milipay.route.repository.model.SourceAllocationPO;
import java.util.List;

public interface SourceAllocationRepository extends BaseRepository<SourceAllocationPO> {

    List<SourceAllocationPO> selectActiveBySource(String sourceNo);
}
