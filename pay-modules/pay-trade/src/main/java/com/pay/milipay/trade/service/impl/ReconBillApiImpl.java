package com.pay.milipay.trade.service.impl;

import com.pay.milipay.adapters.spi.ChannelAdapter;
import com.pay.milipay.contracts.channel.ChannelAdapterProviderApi;
import com.pay.milipay.contracts.channel.ChannelQueryApi;
import com.pay.milipay.contracts.recon.ReconBillApi;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

/**
 * S08：渠道账单拉取桥接实现（对账跑批 T-11）。
 *
 * <p>按"渠道首个 EFFECTIVE 号源"的凭证装配适配器（M08 同款），调用渠道账单接口；
 * 服务商/直连差异由适配器内部按 partnerMode 处理。对账域只依赖
 * {@link ReconBillApi}，不接触凭证明文。</p>
 *
 * <p>无 EFFECTIVE 号源 / 适配器未就绪 → empty（该渠道暂无账单可拉）；
 * 其他异常原样抛出，由执行器计入失败，不伪造成功。</p>
 */
@Service
@ConditionalOnProperty(prefix = "pay.trade", name = "enabled", havingValue = "true")
public class ReconBillApiImpl implements ReconBillApi {

    private static final Logger log = LoggerFactory.getLogger(ReconBillApiImpl.class);

    private final ObjectProvider<ChannelQueryApi> channelQueryApiProvider;
    private final ObjectProvider<ChannelAdapterProviderApi> adapterProvider;

    public ReconBillApiImpl(ObjectProvider<ChannelQueryApi> channelQueryApiProvider,
                            ObjectProvider<ChannelAdapterProviderApi> adapterProvider) {
        this.channelQueryApiProvider = channelQueryApiProvider;
        this.adapterProvider = adapterProvider;
    }

    @Override
    public Optional<Bill> fetchDailyBill(String channelCode, LocalDate settleDate, String operator) {
        if (channelCode == null || channelCode.isBlank() || settleDate == null) {
            return Optional.empty();
        }
        ChannelQueryApi query = channelQueryApiProvider == null
                ? null : channelQueryApiProvider.getIfAvailable();
        ChannelAdapterProviderApi provider = adapterProvider == null
                ? null : adapterProvider.getIfAvailable();
        if (query == null || provider == null) {
            throw new IllegalStateException("对账账单桥接依赖未装配（ChannelQueryApi/AdapterProvider）");
        }
        Optional<String> sourceNo = query.firstEffectiveSource(channelCode);
        if (sourceNo.isEmpty()) {
            log.warn("recon bill skipped: no effective source channel={}", channelCode);
            return Optional.empty();
        }
        String ownerTenant = query.ownerTenantOf(sourceNo.get()).orElse(null);
        if (ownerTenant == null) {
            return Optional.empty();
        }
        ChannelAdapter adapter;
        try {
            adapter = provider.resolveBySource(channelCode, sourceNo.get());
        } catch (RuntimeException e) {
            log.warn("recon bill adapter not ready channel={} source={} err={}",
                    channelCode, sourceNo.get(), e.getMessage());
            return Optional.empty();
        }
        ChannelAdapter.BillResult result = adapter.bill(new ChannelAdapter.BillCommand(
                ownerTenant, sourceNo.get(), settleDate, "ALL"));
        if (result == null || result.content() == null) {
            return Optional.empty();
        }
        return Optional.of(new Bill(result.fileName(),
                new String(result.content(), StandardCharsets.UTF_8)));
    }
}
