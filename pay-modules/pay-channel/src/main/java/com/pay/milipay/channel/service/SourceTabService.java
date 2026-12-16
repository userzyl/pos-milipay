package com.pay.milipay.channel.service;

import com.pay.milipay.channel.repository.model.CostVersionPO;
import com.pay.milipay.channel.repository.model.SourceAppidPO;
import com.pay.milipay.channel.repository.model.SourceCapacityPO;
import com.pay.milipay.channel.repository.model.SourceHealthPO;
import com.pay.milipay.channel.repository.model.SourceScenePO;
import java.time.LocalDateTime;
import java.util.List;

public interface SourceTabService {

    /**
     * 容量与限额命令。
     *
     * @param immediate  true = 临时提额/立即生效；false/null = 常规变更次日 00:00 生效
     * @param operator   操作人（写 audit_by）
     * @param approvalNo 审批单号（放宽限额必须有，写 audit_no）
     */
    public record CapacityCommand(Long id, String sourceNo, String ownerTenantId, Long singleLimit,
                                  Long dailyLimit, Long monthlyLimit, Integer tpsLimit,
                                  Integer warnThreshold, Long tempLimit, LocalDateTime tempExpireAt,
                                  Boolean immediate, String operator, String approvalNo) {

        /** 兼容既有 10 参调用。 */
        public CapacityCommand(Long id, String sourceNo, String ownerTenantId, Long singleLimit,
                               Long dailyLimit, Long monthlyLimit, Integer tpsLimit,
                               Integer warnThreshold, Long tempLimit, LocalDateTime tempExpireAt) {
            this(id, sourceNo, ownerTenantId, singleLimit, dailyLimit, monthlyLimit, tpsLimit,
                    warnThreshold, tempLimit, tempExpireAt, null, null, null);
        }
    }

    public record SceneCommand(Long id, String sourceNo, String ownerTenantId, String sceneCode,
                               Integer opened, String receiptNo, LocalDateTime expireAt) {
    }

    public record AppidCommand(Long id, String sourceNo, String ownerTenantId, String spAppid,
                               String subAppid, String bindStatus) {
    }

    public record ParamCommand(Long id, String sourceNo, String ownerTenantId, String spMchNo,
                               String keyPlain, String certPlain,
                               LocalDateTime certExpireAt, String notifyUrl, Integer timeoutMs,
                               Integer retryTimes, String paramVersion,
                               Integer closeSeconds) {

        /** 兼容既有 11 参调用。 */
        public ParamCommand(Long id, String sourceNo, String ownerTenantId, String spMchNo,
                            String keyPlain, String certPlain, LocalDateTime certExpireAt,
                            String notifyUrl, Integer timeoutMs, Integer retryTimes,
                            String paramVersion) {
            this(id, sourceNo, ownerTenantId, spMchNo, keyPlain, certPlain, certExpireAt,
                    notifyUrl, timeoutMs, retryTimes, paramVersion, null);
        }
    }

    public record ParamView(String sourceNo, String spMchNo, String keyTail,
                            LocalDateTime certExpireAt, String notifyUrl, Integer timeoutMs,
                            Integer retryTimes, String paramVersion, Integer closeSeconds) {

        /** 兼容既有 8 参调用。 */
        public ParamView(String sourceNo, String spMchNo, String keyTail,
                         LocalDateTime certExpireAt, String notifyUrl, Integer timeoutMs,
                         Integer retryTimes, String paramVersion) {
            this(sourceNo, spMchNo, keyTail, certExpireAt, notifyUrl, timeoutMs, retryTimes,
                    paramVersion, null);
        }
    }

    public record CostCommand(Long id, String channelCode, String ownerTenantId, String sourceNo,
                              String versionNo, LocalDateTime effectiveFrom, String itemsJson,
                              String approvedBy, String visibleScope) {
    }

    public SourceCapacityPO capacity(String sourceNo);
    public void saveCapacity(CapacityCommand c);
    public List<SourceScenePO> scenes(String sourceNo);
    public void saveScene(SceneCommand c);
    public List<SourceAppidPO> appids(String sourceNo);
    public void saveAppid(AppidCommand c);
    public ParamView param(String sourceNo);
    public void saveParam(ParamCommand c);
    public List<SourceHealthPO> health(String sourceNo);
    public List<CostVersionPO> costVersions(String sourceNo);
    public void saveCost(CostCommand c);
}
