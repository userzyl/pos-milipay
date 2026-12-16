package com.pay.milipay.merchant.repository;

import com.pay.milipay.merchant.repository.model.MerchantDispositionPO;

/** 风险处置只读台账（§6.9）：仅 select，禁止在商户域写入。 */
public interface MerchantDispositionRepository extends BaseRepository<MerchantDispositionPO> {
}
