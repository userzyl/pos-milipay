package com.pay.milipay.recon.repository.impl;

import com.pay.milipay.recon.repository.ReconReadinessRepository;
import com.pay.milipay.recon.mapper.ReconReadinessMapper;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Repository;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

@Repository
@ConditionalOnProperty(prefix = "pay.recon", name = "enabled", havingValue = "true")
public class ReconReadinessRepositoryImpl implements ReconReadinessRepository {

    private final ReconReadinessMapper mapper;

    public ReconReadinessRepositoryImpl(ReconReadinessMapper mapper) {
        this.mapper = mapper;
    }

    @Override
    public List<String> findOnlineChannels() {
        return mapper.findOnlineChannels();
    }

    @Override
    public long countTenantTrades(String tenantId, LocalDateTime from, LocalDateTime to) {
        return mapper.countTenantTrades(tenantId, from, to);
    }
}
