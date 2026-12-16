package com.pay.milipay.merchant.repository;

import com.pay.milipay.merchant.repository.model.MerchantOutboxMessagePO;

/** outbox_message 基础 CRUD（商户域视图）；查询必须显式带 tenant 谓词。 */
public interface MerchantOutboxMessageRepository extends BaseRepository<MerchantOutboxMessagePO> {
}
