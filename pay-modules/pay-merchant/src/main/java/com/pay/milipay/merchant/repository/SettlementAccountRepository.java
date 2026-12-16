package com.pay.milipay.merchant.repository;

import com.pay.milipay.merchant.repository.BaseRepository;
import com.pay.milipay.merchant.repository.model.SettlementAccountPO;

public interface SettlementAccountRepository extends BaseRepository<SettlementAccountPO> {

    /** F09：锁定读取当前生效账户（同一主体至多一条）。 */
    SettlementAccountPO selectEffectiveForUpdate(String tenantId, String ownerType, String ownerNo);

    /** F09：锁定读取待复核账户（同一主体至多一条）。 */
    SettlementAccountPO selectPendingForUpdate(String tenantId, String ownerType, String ownerNo);

    /** F09：按记录号读取。 */
    SettlementAccountPO selectByAccountId(String tenantId, String accountId);

    /** F09：待复核清单。 */
    java.util.List<SettlementAccountPO> selectPendingByTenant(String tenantId);

    /** S03：最近一次申请时刻（冷静期）。 */
    java.time.LocalDateTime selectLastAppliedAt(String tenantId, String ownerType, String ownerNo);
}
