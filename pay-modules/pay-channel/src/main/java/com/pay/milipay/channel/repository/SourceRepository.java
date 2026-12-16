package com.pay.milipay.channel.repository;

import com.pay.milipay.channel.repository.BaseRepository;
import com.pay.milipay.channel.repository.model.SourcePO;

public interface SourceRepository extends BaseRepository<SourcePO> {

    /** M08：按全局唯一号源码反查归属租户（凭证登记主体）。 */
    String selectOwnerBySourceNo(String sourceNo);

    java.util.List<SourcePO> selectByOwnerTenant(String ownerTenantId);

    SourcePO selectBySourceNo(String sourceNo);

    java.util.List<String> selectOpenScenes(String sourceNo);
}
