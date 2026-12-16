package com.pay.milipay.channel.repository;

import com.pay.milipay.channel.repository.model.SourceCredentialPO;
import java.time.LocalDateTime;
import java.util.List;

/** source_credential（V51）：号源级凭证，版本链只增不改。 */
public interface SourceCredentialRepository extends BaseRepository<SourceCredentialPO> {

    SourceCredentialPO selectActive(String tenantId, String sourceNo);

    /** M06：按环境取 ACTIVE 凭证。 */
    SourceCredentialPO selectActiveEnv(String tenantId, String sourceNo, String env);

    SourceCredentialPO selectByVersion(String tenantId, String sourceNo, String credentialVersion);

    List<SourceCredentialPO> selectBySource(String tenantId, String sourceNo);

    int retireOthers(String tenantId, String sourceNo, String keepVersion, LocalDateTime retiredAt);
}
