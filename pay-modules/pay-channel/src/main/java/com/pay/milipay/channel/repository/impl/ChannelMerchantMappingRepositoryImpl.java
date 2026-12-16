package com.pay.milipay.channel.repository.impl;

import com.pay.milipay.channel.mapper.ChannelMerchantMappingMapper;
import com.pay.milipay.channel.repository.ChannelMerchantMappingRepository;
import com.pay.milipay.channel.repository.model.ChannelMerchantMappingPO;
import java.time.LocalDateTime;
import java.util.List;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Repository;

/** P-D1：映射台账仓储实现。 */
@Repository
@ConditionalOnProperty(prefix = "pay.channel", name = "enabled", havingValue = "true")
public class ChannelMerchantMappingRepositoryImpl
        extends AbstractRepository<ChannelMerchantMappingPO, ChannelMerchantMappingMapper>
        implements ChannelMerchantMappingRepository {

    private final ChannelMerchantMappingMapper mapper;

    public ChannelMerchantMappingRepositoryImpl(ChannelMerchantMappingMapper mapper) {
        super(mapper);
        this.mapper = mapper;
    }

    @Override
    public ChannelMerchantMappingPO selectActive(String tenantId, String mchNo, String channelCode,
                                                 String sourceNo) {
        return mapper.selectActive(tenantId, mchNo, channelCode, sourceNo);
    }

    @Override
    public ChannelMerchantMappingPO selectByHash(String channelCode, String hash) {
        return mapper.selectByHash(channelCode, hash);
    }

    @Override
    public int countActiveByChannel(String tenantId, String mchNo, String channelCode) {
        return mapper.countActiveByChannel(tenantId, mchNo, channelCode);
    }

    @Override
    public List<ChannelMerchantMappingPO> selectByMerchant(String tenantId, String mchNo) {
        return mapper.selectByMerchant(tenantId, mchNo);
    }

    @Override
    public List<ChannelMerchantMappingPO> selectBySource(String sourceNo) {
        return mapper.selectBySource(sourceNo);
    }

    @Override
    public List<ChannelMerchantMappingPO> selectBySp(String spNo) {
        return mapper.selectBySp(spNo);
    }

    @Override
    public int updateStatus(Long id, String tenantId, String status, LocalDateTime expireAt) {
        return mapper.updateStatus(id, tenantId, status, expireAt);
    }

    @Override
    public int updateToken(Long id, String tenantId, String tokenCipher, String refreshCipher,
                           String tokenStatus, LocalDateTime issuedAt, LocalDateTime refreshedAt,
                           LocalDateTime reExpiresAt) {
        return mapper.updateToken(id, tenantId, tokenCipher, refreshCipher, tokenStatus,
                issuedAt, refreshedAt, reExpiresAt);
    }

    @Override
    public int markTokenRevoked(Long id, String tenantId) {
        return mapper.markTokenRevoked(id, tenantId);
    }
}
