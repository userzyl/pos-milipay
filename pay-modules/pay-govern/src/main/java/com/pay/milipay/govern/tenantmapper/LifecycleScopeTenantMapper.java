package com.pay.milipay.govern.tenantmapper;

import java.util.List;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

/** 生命周期作用域：租户库内的商户号（P0-1 按实际 MCH 保全匹配）。 */
@Mapper
public interface LifecycleScopeTenantMapper {

    
    List<String> findMerchantNos(@Param("tenantId") String tenantId);
}
