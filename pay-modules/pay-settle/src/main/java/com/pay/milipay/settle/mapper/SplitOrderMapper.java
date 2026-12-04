package com.pay.milipay.settle.mapper;
import com.baomidou.mybatisplus.core.mapper.BaseMapper; import com.pay.milipay.settle.entity.SplitOrderPO; import org.apache.ibatis.annotations.Mapper;
/** SplitOrder Mapper（结算域平台库）。 */
@Mapper public interface SplitOrderMapper extends BaseMapper<SplitOrderPO> { }
