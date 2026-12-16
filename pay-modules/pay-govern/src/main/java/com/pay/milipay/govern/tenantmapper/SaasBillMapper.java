package com.pay.milipay.govern.tenantmapper;
import com.baomidou.mybatisplus.core.mapper.BaseMapper; import com.pay.milipay.govern.repository.model.SaasBillPO; import org.apache.ibatis.annotations.Mapper;
/** SaasBill Mapper（租户库）。 */
@Mapper public interface SaasBillMapper extends BaseMapper<SaasBillPO> { }
