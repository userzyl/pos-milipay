package com.pay.milipay.channel.service;

import com.pay.milipay.contracts.channel.ChannelMerchantMappingApi;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;

/** P-D1：商户 × 渠道 × 号源映射台账服务。 */
public interface ChannelMerchantMappingService {

    record RegisterCommand(String tenantId, String mchNo, String spNo, String channelCode,
                           String sourceNo, String channelMerchantId, String subAppid,
                           String authAppId, String reportStatus, Set<String> scenes,
                           String appAuthToken, LocalDateTime tokenReExpiresAt,
                           String operator) {
    }

    ChannelMerchantMappingApi.MappingSnapshot register(RegisterCommand command);

    ChannelMerchantMappingApi.MappingSnapshot markStatus(String tenantId, Long id, String status);

    ChannelMerchantMappingApi.MappingSnapshot expire(String tenantId, Long id);

    ChannelMerchantMappingApi.MappingSnapshot saveToken(String tenantId, Long id,
                                                        String appAuthToken,
                                                        String appRefreshToken,
                                                        LocalDateTime reExpiresAt,
                                                        String operator);

    List<ChannelMerchantMappingApi.MappingSnapshot> listByMerchant(String tenantId, String mchNo);

    List<ChannelMerchantMappingApi.MappingSnapshot> listBySource(String sourceNo);

    List<ChannelMerchantMappingApi.MappingSnapshot> listBySp(String spNo);

    /** P-D1：存量凭证 → 台账迁移预览（解密凭证 + 结合 source_allocation 生成草案，不写库）。 */
    List<MigrationDraft> previewFromCredential(String spNo);

    /** P-D1：按预览执行迁移；同一 (渠道, 商户号) 已存在则跳过；需双人确认。 */
    MigrationResult migrateFromCredential(String spNo, Long confirmationId, String operator);

    /**
     * @param status READY / SKIP_EXISTS / NEED_MANUAL
     */
    record MigrationDraft(String tenantId, String mchNo, String spNo, String channelCode,
                          String sourceNo, String channelMerchantIdMasked, String subAppid,
                          java.util.Set<String> scenes, String status, String message) {
    }

    record MigrationResult(int migrated, int skipped, int needManual, List<String> errors) {
    }
}
