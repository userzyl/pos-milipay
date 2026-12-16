package com.pay.milipay.recon.mapper;
import com.baomidou.mybatisplus.core.mapper.BaseMapper; import com.pay.milipay.recon.repository.model.AdjustOrderPO; import org.apache.ibatis.annotations.Mapper;
/** AdjustOrder Mapper（对账域平台库）。 */
@Mapper public interface AdjustOrderMapper extends BaseMapper<AdjustOrderPO> { }
