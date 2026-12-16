package com.pay.milipay.govern.repository;

import java.util.List;
import org.apache.ibatis.annotations.Param;

public interface LifecycleScopeTenantRepository {

    List<String> findMerchantNos(@Param("tenantId") String tenantId);
}
