package com.pay.milipay.channel.repository;

import com.pay.milipay.channel.repository.model.ChannelMerchantMappingPO;
import java.time.LocalDateTime;
import java.util.List;

/** P-D1：映射台账仓储（SQL 见 mapper/channel/ChannelMerchantMappingMapper.xml）。 */
public interface ChannelMerchantMappingRepository extends BaseRepository<ChannelMerchantMappingPO> {

    ChannelMerchantMappingPO selectActive(String tenantId, String mchNo, String channelCode,
                                          String sourceNo);

    int countActiveByChannel(String tenantId, String mchNo, String channelCode);

    ChannelMerchantMappingPO selectByHash(String channelCode, String hash);

    List<ChannelMerchantMappingPO> selectByMerchant(String tenantId, String mchNo);

    List<ChannelMerchantMappingPO> selectBySource(String sourceNo);

    List<ChannelMerchantMappingPO> selectBySp(String spNo);

    int updateStatus(Long id, String tenantId, String status, LocalDateTime expireAt);

    int updateToken(Long id, String tenantId, String tokenCipher, String refreshCipher,
                    String tokenStatus, LocalDateTime issuedAt, LocalDateTime refreshedAt,
                    LocalDateTime reExpiresAt);

    int markTokenRevoked(Long id, String tenantId);
}
