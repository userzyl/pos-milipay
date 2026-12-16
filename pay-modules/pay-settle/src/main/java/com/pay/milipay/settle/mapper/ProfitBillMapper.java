package com.pay.milipay.settle.mapper;
import com.baomidou.mybatisplus.core.mapper.BaseMapper; import com.pay.milipay.settle.repository.model.ProfitBillPO; import org.apache.ibatis.annotations.Mapper;
/** ProfitBill Mapper（结算域平台库）。 */
@Mapper public interface ProfitBillMapper extends BaseMapper<ProfitBillPO> { }
