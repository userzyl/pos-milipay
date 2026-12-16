package com.pay.milipay.govern.tenantmapper;
import com.baomidou.mybatisplus.core.mapper.BaseMapper; import com.pay.milipay.govern.repository.model.SaasSubscriptionPO; import org.apache.ibatis.annotations.Mapper;
/** SaasSubscription Mapper（租户库）。 */
@Mapper public interface SaasSubscriptionMapper extends BaseMapper<SaasSubscriptionPO> { }
