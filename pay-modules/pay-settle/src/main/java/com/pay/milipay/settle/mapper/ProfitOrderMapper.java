package com.pay.milipay.settle.mapper;
import com.baomidou.mybatisplus.core.mapper.BaseMapper; import com.pay.milipay.settle.repository.model.ProfitOrderPO; import org.apache.ibatis.annotations.Mapper;
/** ProfitOrder Mapper（结算域平台库）。 */
@Mapper public interface ProfitOrderMapper extends BaseMapper<ProfitOrderPO> { }
