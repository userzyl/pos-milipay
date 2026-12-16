package com.pay.milipay.reverse.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.pay.milipay.reverse.repository.model.RefundOrderTracePO;
import org.apache.ibatis.annotations.Mapper;

/** RefundOrderTrace Mapper（逆向域平台库）。 */
@Mapper
public interface RefundOrderTraceMapper extends BaseMapper<RefundOrderTracePO> {
}
