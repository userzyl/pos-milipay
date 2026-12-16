package com.pay.milipay.channel.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.pay.milipay.channel.repository.model.ChannelMerchantMappingPO;
import java.time.LocalDateTime;
import java.util.List;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

/** P-D1：商户 × 渠道 × 号源映射台账；SQL 一律写在 XML。 */
@Mapper
public interface ChannelMerchantMappingMapper extends BaseMapper<ChannelMerchantMappingPO> {

    ChannelMerchantMappingPO selectActive(@Param("tenantId") String tenantId,
                                          @Param("mchNo") String mchNo,
                                          @Param("channelCode") String channelCode,
                                          @Param("sourceNo") String sourceNo);

    int countActiveByChannel(@Param("tenantId") String tenantId,
                             @Param("mchNo") String mchNo,
                             @Param("channelCode") String channelCode);

    ChannelMerchantMappingPO selectByHash(@Param("channelCode") String channelCode,
                                          @Param("hash") String hash);

    List<ChannelMerchantMappingPO> selectByMerchant(@Param("tenantId") String tenantId,
                                                    @Param("mchNo") String mchNo);

    List<ChannelMerchantMappingPO> selectBySource(@Param("sourceNo") String sourceNo);

    List<ChannelMerchantMappingPO> selectBySp(@Param("spNo") String spNo);

    int updateStatus(@Param("id") Long id, @Param("tenantId") String tenantId,
                     @Param("status") String status, @Param("expireAt") LocalDateTime expireAt);

    int updateToken(@Param("id") Long id, @Param("tenantId") String tenantId,
                    @Param("tokenCipher") String tokenCipher,
                    @Param("refreshCipher") String refreshCipher,
                    @Param("tokenStatus") String tokenStatus,
                    @Param("issuedAt") LocalDateTime issuedAt,
                    @Param("refreshedAt") LocalDateTime refreshedAt,
                    @Param("reExpiresAt") LocalDateTime reExpiresAt);

    int markTokenRevoked(@Param("id") Long id, @Param("tenantId") String tenantId);
}
