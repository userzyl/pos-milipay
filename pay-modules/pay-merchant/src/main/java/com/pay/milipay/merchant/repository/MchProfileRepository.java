package com.pay.milipay.merchant.repository;

import com.pay.milipay.merchant.repository.BaseRepository;
import com.pay.milipay.merchant.repository.model.MchProfilePO;

public interface MchProfileRepository extends BaseRepository<MchProfilePO> {

    /** S04：服务商变更时按"商户租户 = 商户号"定位。 */
    MchProfilePO selectOwnedMerchant(String mchNo, String spNo);

    /** S04：tenant_id <> mch_no 的存量脏数据只读清单。 */
    java.util.List<MchProfilePO> selectTenantMismatch();
}
