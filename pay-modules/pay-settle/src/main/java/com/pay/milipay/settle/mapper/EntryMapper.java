package com.pay.milipay.settle.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.pay.milipay.settle.entity.EntryPO;
import org.apache.ibatis.annotations.Mapper;

/** Entry Mapper（结算域平台库）。 */
@Mapper
public interface EntryMapper extends BaseMapper<EntryPO> {
}
