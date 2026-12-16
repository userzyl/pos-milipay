package com.pay.milipay.channel.repository.impl;

import com.pay.milipay.channel.mapper.SourceCredentialMapper;
import com.pay.milipay.channel.repository.SourceCredentialRepository;
import com.pay.milipay.channel.repository.model.SourceCredentialPO;
import java.time.LocalDateTime;
import java.util.List;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Repository;

@Repository
@ConditionalOnProperty(prefix = "pay.channel", name = "enabled", havingValue = "true")
public class SourceCredentialRepositoryImpl
        extends AbstractRepository<SourceCredentialPO, SourceCredentialMapper>
        implements SourceCredentialRepository {

    private final SourceCredentialMapper mapper;

    public SourceCredentialRepositoryImpl(SourceCredentialMapper mapper) {
        super(mapper);
        this.mapper = mapper;
    }

    @Override
    public SourceCredentialPO selectActive(String tenantId, String sourceNo) {
        return mapper.selectActive(tenantId, sourceNo);
    }

    @Override
    public SourceCredentialPO selectActiveEnv(String tenantId, String sourceNo, String env) {
        return mapper.selectActiveEnv(tenantId, sourceNo, env);
    }

    @Override
    public SourceCredentialPO selectByVersion(String tenantId, String sourceNo, String credentialVersion) {
        return mapper.selectByVersion(tenantId, sourceNo, credentialVersion);
    }

    @Override
    public List<SourceCredentialPO> selectBySource(String tenantId, String sourceNo) {
        return mapper.selectBySource(tenantId, sourceNo);
    }

    @Override
    public int retireOthers(String tenantId, String sourceNo, String keepVersion, LocalDateTime retiredAt) {
        return mapper.retireOthers(tenantId, sourceNo, keepVersion, retiredAt);
    }
}
