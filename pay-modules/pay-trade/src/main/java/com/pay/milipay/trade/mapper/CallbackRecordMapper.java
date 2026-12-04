package com.pay.milipay.trade.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.pay.milipay.trade.entity.CallbackRecordPO;
import org.apache.ibatis.annotations.Mapper;

/** CallbackRecord Mapper（交易域平台库）。 */
@Mapper
public interface CallbackRecordMapper extends BaseMapper<CallbackRecordPO> {
}
