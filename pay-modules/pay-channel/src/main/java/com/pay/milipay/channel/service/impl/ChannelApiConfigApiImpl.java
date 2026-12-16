package com.pay.milipay.channel.service.impl;

import com.pay.milipay.channel.repository.ChannelApiConfigRepository;
import com.pay.milipay.channel.repository.model.ChannelApiConfigPO;
import com.pay.milipay.contracts.channel.ChannelApiConfigApi;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

/**
 * TRD-08：渠道场景接口地址由 channel_api_config 提供（mapper.xml 查询）。
 * 适配器只做 HTTP，本服务不向适配器暴露凭据之外的任何硬编码路径。
 */
@Service
@ConditionalOnProperty(prefix = "pay.channel", name = "enabled", havingValue = "true")
public class ChannelApiConfigApiImpl implements ChannelApiConfigApi {

    private final ChannelApiConfigRepository repository;

    public ChannelApiConfigApiImpl(ChannelApiConfigRepository repository) {
        this.repository = repository;
    }

    @Override
    public Optional<Endpoint> endpoint(String channelCode, String sceneCode) {
        return endpoint(channelCode, sceneCode, MODE_DIRECT);
    }

    @Override
    public Optional<Endpoint> endpoint(String channelCode, String sceneCode, String mode) {
        if (channelCode == null || sceneCode == null) {
            return Optional.empty();
        }
        String channel = channelCode.trim().toUpperCase(Locale.ROOT);
        String scene = sceneCode.trim().toUpperCase(Locale.ROOT);
        return endpoints(channel, mode).stream()
                .filter(e -> e.sceneCode().equals(scene))
                .findFirst();
    }

    @Override
    public List<Endpoint> endpoints(String channelCode) {
        return endpoints(channelCode, MODE_DIRECT);
    }

    @Override
    public List<Endpoint> endpoints(String channelCode, String mode) {
        if (channelCode == null || channelCode.isBlank()) {
            return List.of();
        }
        String channel = channelCode.trim().toUpperCase(Locale.ROOT);
        String normalizedMode = mode == null || mode.isBlank()
                ? MODE_DIRECT : mode.trim().toUpperCase(Locale.ROOT);
        List<ChannelApiConfigPO> rows = repository.selectEnabledByChannelAndMode(channel, normalizedMode);
        if (rows == null || rows.isEmpty()) {
            // 兼容 mode 列上线前的存量数据（列值为 null）与只按渠道查询的旧数据源：
            // 仍按请求模式过滤，不把 PARTNER 路径当 DIRECT 用。
            rows = repository.selectEnabledByChannel(channel).stream()
                    .filter(po -> po.mode == null || po.mode.isBlank()
                            || normalizedMode.equalsIgnoreCase(po.mode))
                    .toList();
        }
        return rows.stream().map(ChannelApiConfigApiImpl::toEndpoint).toList();
    }

    private static Endpoint toEndpoint(ChannelApiConfigPO po) {
        return new Endpoint(po.channelCode, po.sceneCode, po.apiPath, po.httpMethod,
                po.contentType, po.mode);
    }
}
