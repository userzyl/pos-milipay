package com.pay.milipay.merchant.service.impl;

import com.pay.milipay.common.error.BizException;
import com.pay.milipay.common.error.CommonErrorCode;
import com.pay.milipay.merchant.repository.DirectAgreementHistoryRepository;
import com.pay.milipay.merchant.repository.DirectProfileRepository;
import com.pay.milipay.merchant.repository.Query;
import com.pay.milipay.merchant.repository.StoreRepository;
import com.pay.milipay.merchant.repository.model.DirectAgreementHistoryPO;
import com.pay.milipay.merchant.repository.model.DirectProfilePO;
import com.pay.milipay.merchant.repository.model.StorePO;
import com.pay.milipay.merchant.service.DmSelfService;
import com.pay.milipay.merchant.service.SettleAccountService;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 直连自助能力实现（§7.1）。
 *
 * <p>四前置真实取数：协议取 direct_profile（商户号/协议版本/到期日）；渠道能力取
 * {@code ChannelQueryApi.capabilities}；风控取 {@code RiskApi.evaluate}（仅 PASS 算通过）；
 * 独立结算取结算账户当前状态 EFFECTIVE。任一依赖未装配 → 该前置判 false 并给出说明，
 * <b>不伪造通过</b>。</p>
 */
@Service
@ConditionalOnProperty(prefix = "pay.merchant", name = "enabled", havingValue = "true")
public class DmSelfServiceImpl implements DmSelfService {

    private final DirectProfileRepository directRepository;
    private final DirectAgreementHistoryRepository agreementHistoryRepository;
    private final StoreRepository storeRepository;
    private final SettleAccountService settleAccountService;
    private final ObjectProvider<com.pay.milipay.contracts.channel.ChannelQueryApi> channelQueryProvider;
    private final ObjectProvider<com.pay.milipay.contracts.risk.RiskApi> riskApiProvider;

    public DmSelfServiceImpl(DirectProfileRepository directRepository,
                            DirectAgreementHistoryRepository agreementHistoryRepository,
                            StoreRepository storeRepository,
                            SettleAccountService settleAccountService,
                            ObjectProvider<com.pay.milipay.contracts.channel.ChannelQueryApi>
                                    channelQueryProvider,
                            ObjectProvider<com.pay.milipay.contracts.risk.RiskApi> riskApiProvider) {
        this.directRepository = directRepository;
        this.agreementHistoryRepository = agreementHistoryRepository;
        this.storeRepository = storeRepository;
        this.settleAccountService = settleAccountService;
        this.channelQueryProvider = channelQueryProvider;
        this.riskApiProvider = riskApiProvider;
    }

    @Override
    public SignsView signs(String tenantId, String mchNo) {
        DirectProfilePO direct = requireDirect(tenantId, mchNo);
        List<SignRow> rows = new ArrayList<>();
        String status = signed(direct) ? "SIGNED" : "EXPIRED";
        rows.add(new SignRow(direct.channelCode, direct.channelCode, direct.channelMchNo,
                direct.agreementVersion, status, direct.effectiveFrom, direct.expireAt, null));
        if (agreementHistoryRepository != null) {
            for (DirectAgreementHistoryPO history : agreementHistoryRepository.selectList(
                    new Query<DirectAgreementHistoryPO>().eq("tenant_id", tenantId)
                            .eq("mch_no", mchNo).orderByDesc("id").last("LIMIT 20"))) {
                rows.add(new SignRow(history.channelCode, history.channelCode,
                        history.channelMchNo, history.agreementVersion,
                        history.expireAt != null && history.expireAt.isBefore(LocalDateTime.now())
                                ? "EXPIRED" : "SIGNED",
                        history.effectiveFrom, history.expireAt, null));
            }
        }
        return new SignsView(mchNo, rows);
    }

    @Override
    public SettleConfigView settleConfig(String tenantId, String mchNo) {
        DirectProfilePO direct = requireDirect(tenantId, mchNo);
        SettleAccountService.AccountView account = null;
        try {
            account = settleAccountService.current(tenantId, "DIRECT", mchNo);
        } catch (RuntimeException ignore) {
            // 未配置结算账户不算异常：页面展示"未配置"，合单前置判 false。
        }
        List<SettleStoreRow> stores = new ArrayList<>();
        for (StorePO store : storeRepository.selectList(new Query<StorePO>()
                .eq("tenant_id", tenantId).eq("mch_no", mchNo).orderByDesc("id"))) {
            stores.add(new SettleStoreRow(store.storeNo, store.storeName, direct.settleMode,
                    false, account == null ? null : account.accountNoMask()));
        }
        boolean verified = account != null && "EFFECTIVE".equals(account.status());
        return new SettleConfigView(mchNo, direct.settleMode,
                null,
                account == null ? null : account.accountNoMask(),
                account == null ? null : account.bankName(), verified,
                account == null ? null : account.effectiveAt(), stores);
    }

    @Override
    public CombineView combineStatus(String tenantId, String mchNo) {
        DirectProfilePO direct = requireDirect(tenantId, mchNo);
        return new CombineView(direct.combinePayEnabled != null && direct.combinePayEnabled == 1,
                preconditions(tenantId, mchNo, direct));
    }

    @Override
    @Transactional
    public CombineView setCombine(String tenantId, String mchNo, boolean enabled, String operator) {
        DirectProfilePO direct = requireDirect(tenantId, mchNo);
        if (enabled) {
            List<Precondition> checks = preconditions(tenantId, mchNo, direct);
            for (Precondition check : checks) {
                if (!check.passed()) {
                    throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION,
                            "合单四前置未满足：" + check.label() + "；缺一不允许开启");
                }
            }
        }
        direct.combinePayEnabled = enabled ? 1 : 0;
        direct.updatedAt = LocalDateTime.now();
        direct.updatedBy = operator == null || operator.isBlank() ? "system" : operator;
        direct.version = direct.version == null ? 1 : direct.version + 1;
        directRepository.updateById(direct);
        return new CombineView(enabled, preconditions(tenantId, mchNo, direct));
    }

    private List<Precondition> preconditions(String tenantId, String mchNo,
                                             DirectProfilePO direct) {
        List<Precondition> checks = new ArrayList<>();
        checks.add(new Precondition("AGREEMENT", "协议允许（已签约且在有效期内）",
                signed(direct)));
        checks.add(new Precondition("CHANNEL", "渠道支持合单", channelSupportsCombine(direct)));
        checks.add(new Precondition("RISK", "风控通过（无拒绝/转人工）", riskPassed(tenantId, mchNo)));
        checks.add(new Precondition("SETTLE", "已完成独立结算配置", settleReady(tenantId, mchNo)));
        return checks;
    }

    private boolean signed(DirectProfilePO direct) {
        if (direct.channelMchNo == null || direct.channelMchNo.isBlank()
                || direct.agreementVersion == null || direct.agreementVersion.isBlank()) {
            return false;
        }
        return direct.expireAt == null || direct.expireAt.isAfter(LocalDateTime.now());
    }

    private boolean channelSupportsCombine(DirectProfilePO direct) {
        com.pay.milipay.contracts.channel.ChannelQueryApi api =
                channelQueryProvider == null ? null : channelQueryProvider.getIfAvailable();
        if (api == null || direct.channelCode == null) {
            return false;
        }
        try {
            return api.capabilities(direct.channelCode).stream()
                    .anyMatch(capability -> "COMBINE".equals(capability.trim().toUpperCase(Locale.ROOT)));
        } catch (RuntimeException e) {
            return false;
        }
    }

    private boolean riskPassed(String tenantId, String mchNo) {
        com.pay.milipay.contracts.risk.RiskApi api =
                riskApiProvider == null ? null : riskApiProvider.getIfAvailable();
        if (api == null) {
            return false;
        }
        try {
            com.pay.milipay.contracts.risk.RiskApi.RiskDecision decision = api.evaluate(
                    new com.pay.milipay.contracts.risk.RiskApi.RiskRequest(tenantId, mchNo, null,
                            null, 0L, null, null, null, LocalDateTime.now(), 0));
            return decision != null && decision.passed();
        } catch (RuntimeException e) {
            return false;
        }
    }

    private boolean settleReady(String tenantId, String mchNo) {
        try {
            SettleAccountService.AccountView account =
                    settleAccountService.current(tenantId, "DIRECT", mchNo);
            return account != null && "EFFECTIVE".equals(account.status());
        } catch (RuntimeException e) {
            return false;
        }
    }

    private DirectProfilePO requireDirect(String tenantId, String mchNo) {
        DirectProfilePO direct = directRepository.selectOne(new Query<DirectProfilePO>()
                .eq("tenant_id", tenantId).eq("mch_no", mchNo).orderByDesc("id").last("LIMIT 1"));
        if (direct == null) {
            throw new BizException(CommonErrorCode.RESOURCE_NOT_FOUND, "直连签约信息不存在");
        }
        return direct;
    }
}
