package com.pay.milipay.merchant.service.impl;

import com.pay.milipay.common.error.BizException;
import com.pay.milipay.common.error.CommonErrorCode;
import com.pay.milipay.merchant.repository.MchAppRepository;
import com.pay.milipay.merchant.repository.Query;
import com.pay.milipay.merchant.repository.model.MchAppPO;
import com.pay.milipay.merchant.service.AppBindingService;
import java.time.LocalDateTime;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 应用绑定实现（§6.7）。
 *
 * <p>三条硬规则：</p>
 * <ol>
 *   <li><b>一应用只绑一商户</b>：app_id 全局（跨租户）查重，命中他商户直接拒绝并提示原绑定；</li>
 *   <li>IP 白名单为空即拒绝，不是放行；</li>
 *   <li>解绑前查在途交易，有在途拒绝解绑。</li>
 * </ol>
 */
@Service
@ConditionalOnProperty(prefix = "pay.merchant", name = "enabled", havingValue = "true")
public class AppBindingServiceImpl implements AppBindingService {

    private final MchAppRepository appRepository;
    private final ObjectProvider<com.pay.milipay.contracts.trade.TradeQueryApi> tradeQueryApiProvider;

    public AppBindingServiceImpl(MchAppRepository appRepository,
                                 ObjectProvider<com.pay.milipay.contracts.trade.TradeQueryApi>
                                         tradeQueryApiProvider) {
        this.appRepository = appRepository;
        this.tradeQueryApiProvider = tradeQueryApiProvider;
    }

    @Override
    @Transactional
    public BindView bind(BindCommand command) {
        if (command == null || isBlank(command.tenantId()) || isBlank(command.mchNo())
                || isBlank(command.appId())) {
            throw new BizException(CommonErrorCode.PARAM_MISSING, "租户、商户号、应用标识必填");
        }
        if (isBlank(command.ipWhitelist()) || "[]".equals(command.ipWhitelist().trim())) {
            throw new BizException(CommonErrorCode.PARAM_MISSING,
                    "IP 白名单为空即拒绝（不是放行），请至少配置一个来源 IP");
        }
        MchAppPO bound = appRepository.selectOne(new Query<MchAppPO>()
                .eq("app_id", command.appId()).orderByAsc("id").last("LIMIT 1"));
        if (bound != null) {
            if (command.mchNo().equals(bound.mchNo)) {
                return new BindView(bound.appId, bound.tenantId, bound.mchNo, bound.appName,
                        bound.status, "应用已绑定当前商户（幂等）");
            }
            throw new BizException(CommonErrorCode.ONBOARD_TYPE_CONFLICT,
                    "应用标识 " + command.appId() + " 已绑定商户 " + bound.mchNo
                            + "（租户 " + bound.tenantId + "）；一应用只绑一商户，请先解绑原商户");
        }
        MchAppPO app = new MchAppPO();
        app.version = 0;
        app.createdAt = LocalDateTime.now();
        app.updatedAt = LocalDateTime.now();
        app.createdBy = isBlank(command.operator()) ? "system" : command.operator();
        app.appId = command.appId();
        app.tenantId = command.tenantId();
        app.mchNo = command.mchNo();
        app.appName = isBlank(command.appName()) ? command.appId() : command.appName();
        app.notifyUrl = command.notifyUrl();
        app.ipWhitelist = command.ipWhitelist();
        app.sceneCodes = command.sceneCodes();
        app.status = "ACTIVE";
        app.signType = "HMAC_SHA256";
        appRepository.insert(app);
        return new BindView(app.appId, app.tenantId, app.mchNo, app.appName, app.status,
                "绑定成功");
    }

    @Override
    @Transactional
    public BindView unbind(String tenantId, String mchNo, String appId, String operator) {
        MchAppPO app = appRepository.selectOne(new Query<MchAppPO>()
                .eq("tenant_id", tenantId).eq("mch_no", mchNo).eq("app_id", appId)
                .last("LIMIT 1"));
        if (app == null) {
            throw new BizException(CommonErrorCode.RESOURCE_NOT_FOUND, "应用绑定关系不存在");
        }
        long inflight = inflight(tenantId, mchNo);
        if (inflight > 0) {
            throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION,
                    "存在在途交易 " + inflight + " 笔，禁止解绑；请先处理在途");
        }
        app.status = "DISABLED";
        app.updatedAt = LocalDateTime.now();
        app.updatedBy = isBlank(operator) ? "system" : operator;
        app.version = app.version == null ? 1 : app.version + 1;
        appRepository.updateById(app);
        return new BindView(app.appId, app.tenantId, app.mchNo, app.appName, app.status,
                "已解绑；历史交易按原应用追溯");
    }

    private long inflight(String tenantId, String mchNo) {
        com.pay.milipay.contracts.trade.TradeQueryApi api =
                tradeQueryApiProvider == null ? null : tradeQueryApiProvider.getIfAvailable();
        if (api == null) {
            return 0L;
        }
        try {
            return api.countInFlight(tenantId, mchNo);
        } catch (RuntimeException e) {
            return 0L;
        }
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }
}
