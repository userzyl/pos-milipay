package com.pay.milipay.channel.service;

import com.pay.milipay.channel.repository.Query;
import com.pay.milipay.channel.repository.ChannelMerchantMappingRepository;
import com.pay.milipay.channel.repository.SourceCredentialRepository;
import com.pay.milipay.channel.repository.SourceParamRepository;
import com.pay.milipay.channel.repository.SourceRepository;
import com.pay.milipay.channel.repository.model.SourceCredentialPO;
import com.pay.milipay.channel.repository.model.ChannelMerchantMappingPO;
import com.pay.milipay.channel.repository.model.SourcePO;
import com.pay.milipay.channel.repository.model.SourceParamPO;
import com.pay.milipay.contracts.govern.AlertApi;
import com.pay.milipay.contracts.govern.JobExecutor;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/**
 * T-32 证书到期预警（§4.12.2）：30/15/7 天三级告警；已过期把号源置 SUSPENDED。
 *
 * <p>数据来源：{@code source_credential.expire_at} 与 {@code source_param.cert_expire_at}。
 * 同一号源取最早到期日；告警按 (规则码, 号源+到期日) 去重，避免每 5 分钟刷屏。</p>
 */
@Component
@ConditionalOnProperty(prefix = "pay.channel", name = "enabled", havingValue = "true")
public class CredentialExpiryAlertJobExecutor implements JobExecutor {

    private static final Logger log = LoggerFactory.getLogger(CredentialExpiryAlertJobExecutor.class);

    private final SourceRepository sourceRepository;
    private final SourceCredentialRepository credentialRepository;
    private final SourceParamRepository paramRepository;
    private final ObjectProvider<AlertApi> alertApiProvider;

    /** F15 阶段 2：支付宝授权令牌到期预警；未装配时跳过。 */
    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private ChannelMerchantMappingRepository mappingRepository;

    public CredentialExpiryAlertJobExecutor(SourceRepository sourceRepository,
                                            SourceCredentialRepository credentialRepository,
                                            SourceParamRepository paramRepository,
                                            ObjectProvider<AlertApi> alertApiProvider) {
        this.sourceRepository = sourceRepository;
        this.credentialRepository = credentialRepository;
        this.paramRepository = paramRepository;
        this.alertApiProvider = alertApiProvider;
    }

    @Override
    public String jobCode() {
        return "T-32";
    }

    @Override
    public Result execute(Integer shardNo) {
        Map<String, LocalDateTime> earliest = new LinkedHashMap<>();
        for (SourceCredentialPO credential : credentialRepository.selectList(
                new Query<SourceCredentialPO>().eq("status", "ACTIVE"))) {
            merge(earliest, credential.sourceNo, credential.expireAt);
        }
        for (SourceParamPO param : paramRepository.selectList(new Query<SourceParamPO>())) {
            merge(earliest, param.sourceNo, param.certExpireAt);
        }

        AlertApi alertApi = alertApiProvider == null ? null : alertApiProvider.getIfAvailable();
        LocalDate today = LocalDate.now();
        int alerted = 0;
        int suspended = 0;
        for (Map.Entry<String, LocalDateTime> entry : earliest.entrySet()) {
            String sourceNo = entry.getKey();
            LocalDate expire = entry.getValue().toLocalDate();
            long days = ChronoUnit.DAYS.between(today, expire);
            if (days <= 0) {
                if (suspend(sourceNo)) {
                    suspended++;
                }
                continue;
            }
            if (days > 30 || alertApi == null) {
                continue;
            }
            int tier = days <= 7 ? 7 : days <= 15 ? 15 : 30;
            String rule = "SOURCE_CERT_EXPIRE_" + tier;
            String objectRef = sourceNo + "|" + expire;
            if (!alertApi.existsOpen(rule, objectRef)) {
                alertApi.raise("P1", rule, objectRef);
                alerted++;
            }
        }
        return new Result(true, earliest.size(), 0,
                "alerted=" + alerted + " suspended=" + suspended + " tokenAlerted="
                        + alertTokenExpiry(alertApi, today));
    }

    /** F15 阶段 2：令牌刷新到期前 30/15/7 天预警；默认不自动刷新（A02/A04）。 */
    private int alertTokenExpiry(AlertApi alertApi, LocalDate today) {
        if (alertApi == null || mappingRepository == null) {
            return 0;
        }
        int alerted = 0;
        for (ChannelMerchantMappingPO mapping : mappingRepository.selectList(
                new Query<ChannelMerchantMappingPO>()
                        .eq("status", "ACTIVE").eq("channel_code", "ALIPAY")
                        .eq("token_status", "VALID").isNotNull("token_re_expires_at"))) {
            LocalDate expire = mapping.tokenReExpiresAt.toLocalDate();
            long days = ChronoUnit.DAYS.between(today, expire);
            if (days < 0 || days > 30) {
                continue;
            }
            int tier = days <= 7 ? 7 : days <= 15 ? 15 : 30;
            String rule = "ALIPAY_TOKEN_EXPIRE_" + tier;
            String objectRef = mapping.mchNo + "|" + mapping.sourceNo + "|" + expire;
            if (!alertApi.existsOpen(rule, objectRef)) {
                alertApi.raise("P1", rule, objectRef);
                alerted++;
            }
        }
        return alerted;
    }

    private static void merge(Map<String, LocalDateTime> map, String sourceNo, LocalDateTime expireAt) {
        if (sourceNo == null || sourceNo.isBlank() || expireAt == null) {
            return;
        }
        map.merge(sourceNo, expireAt, (left, right) -> left.isBefore(right) ? left : right);
    }

    /** 已过期号源停止出量；已停用/下线的不重复写。 */
    private boolean suspend(String sourceNo) {
        SourcePO source = sourceRepository.selectOne(new Query<SourcePO>()
                .eq("source_no", sourceNo).last("LIMIT 1"));
        if (source == null || "SUSPENDED".equals(source.status) || "OFFLINE".equals(source.status)) {
            return false;
        }
        source.status = "SUSPENDED";
        source.updatedAt = LocalDateTime.now();
        try {
            sourceRepository.updateById(source);
            return true;
        } catch (RuntimeException e) {
            log.warn("source suspend failed sourceNo={}", sourceNo, e);
            return false;
        }
    }
}
