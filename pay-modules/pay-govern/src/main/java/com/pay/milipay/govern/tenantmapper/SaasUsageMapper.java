package com.pay.milipay.govern.tenantmapper;
import com.baomidou.mybatisplus.core.mapper.BaseMapper; import com.pay.milipay.govern.entity.SaasUsagePO; import org.apache.ibatis.annotations.Mapper;
/** SaasUsage Mapper（租户库）。 */
@Mapper public interface SaasUsageMapper extends BaseMapper<SaasUsagePO> { }
