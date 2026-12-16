package com.pay.milipay.merchant.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.pay.milipay.merchant.repository.model.MerchantDispositionPO;
import org.apache.ibatis.annotations.Mapper;

/** disposition_record 只读 Mapper（§6.9）；商户域只做 select，不提供写操作。 */
@Mapper
public interface MerchantDispositionMapper extends BaseMapper<MerchantDispositionPO> {
}
