package com.pay.milipay.settle.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.pay.milipay.settle.repository.model.VoucherPO;
import org.apache.ibatis.annotations.Mapper;

/** Voucher Mapper（结算域平台库）。 */
@Mapper
public interface VoucherMapper extends BaseMapper<VoucherPO> {
}
