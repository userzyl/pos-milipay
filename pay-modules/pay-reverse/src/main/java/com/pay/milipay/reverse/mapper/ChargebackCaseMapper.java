package com.pay.milipay.reverse.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.pay.milipay.reverse.repository.model.ChargebackCasePO;
import org.apache.ibatis.annotations.Mapper;

/** ChargebackCase Mapper（逆向域平台库）。 */
@Mapper
public interface ChargebackCaseMapper extends BaseMapper<ChargebackCasePO> {
}
