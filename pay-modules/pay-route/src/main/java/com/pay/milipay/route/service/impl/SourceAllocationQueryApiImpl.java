package com.pay.milipay.route.service.impl;

import com.pay.milipay.contracts.route.SourceAllocationQueryApi;
import com.pay.milipay.route.repository.SourceAllocationRepository;
import com.pay.milipay.route.repository.model.SourceAllocationPO;
import java.util.List;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

/**
 * P-D1：号源分配只读契约实现。
 */
@Service
@ConditionalOnProperty(prefix = "pay.route", name = "enabled", havingValue = "true")
public class SourceAllocationQueryApiImpl implements SourceAllocationQueryApi {

    private final SourceAllocationRepository allocationRepository;

    public SourceAllocationQueryApiImpl(SourceAllocationRepository allocationRepository) {
        this.allocationRepository = allocationRepository;
    }

    @Override
    public List<Allocation> activeBySource(String sourceNo) {
        if (sourceNo == null || sourceNo.isBlank()) {
            return List.of();
        }
        return allocationRepository.selectActiveBySource(sourceNo).stream()
                .map(SourceAllocationQueryApiImpl::toView)
                .toList();
    }

    private static Allocation toView(SourceAllocationPO po) {
        return new Allocation(po.tenantId, po.sourceNo, po.mchNo, po.scene);
    }
}
