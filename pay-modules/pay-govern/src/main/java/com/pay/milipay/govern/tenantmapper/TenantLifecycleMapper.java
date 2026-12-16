package com.pay.milipay.govern.tenantmapper;
import com.baomidou.mybatisplus.core.mapper.BaseMapper; import com.pay.milipay.govern.repository.model.TenantLifecyclePO; import org.apache.ibatis.annotations.Mapper;
/** TenantLifecycle Mapper（租户库，六态唯一状态源）。 */
@Mapper public interface TenantLifecycleMapper extends BaseMapper<TenantLifecyclePO> { }
