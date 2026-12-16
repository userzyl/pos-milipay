package com.pay.milipay.settle.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.pay.milipay.settle.repository.model.DailyBalanceCheckPO;
import org.apache.ibatis.annotations.Mapper;

/** 每日余额巡检 Mapper（结算域平台库）。 */
@Mapper
public interface DailyBalanceCheckMapper extends BaseMapper<DailyBalanceCheckPO> {
}
