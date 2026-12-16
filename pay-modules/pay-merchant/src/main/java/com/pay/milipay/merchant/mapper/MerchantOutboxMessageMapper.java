package com.pay.milipay.merchant.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.pay.milipay.merchant.repository.model.MerchantOutboxMessagePO;
import org.apache.ibatis.annotations.Mapper;

/** outbox_message 基础 CRUD（商户域视图）；复杂查询必须显式带 tenant 谓词。 */
@Mapper
public interface MerchantOutboxMessageMapper extends BaseMapper<MerchantOutboxMessagePO> {
}
