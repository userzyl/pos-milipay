package com.pay.milipay.settle.mapper;
import com.baomidou.mybatisplus.core.mapper.BaseMapper; import com.pay.milipay.settle.repository.model.SplitReceiverPO; import org.apache.ibatis.annotations.Mapper;
/** SplitReceiver Mapper（结算域平台库）。 */
@Mapper public interface SplitReceiverMapper extends BaseMapper<SplitReceiverPO> { }
