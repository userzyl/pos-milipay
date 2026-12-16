package com.pay.milipay.recon.repository;

import java.time.LocalDateTime;
import java.util.List;
import org.apache.ibatis.annotations.Param;

public interface ReconReadinessRepository {

    List<String> findOnlineChannels();
    long countTenantTrades(@Param("tenantId") String tenantId, @Param("from") LocalDateTime from, @Param("to") LocalDateTime to);
}
