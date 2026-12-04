package com.pay.milipay.channel.service;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.pay.milipay.channel.entity.ChannelCapabilityPO;
import com.pay.milipay.channel.entity.ChannelPO;
import com.pay.milipay.channel.entity.CostVersionPO;
import com.pay.milipay.channel.entity.SourcePO;
import com.pay.milipay.channel.entity.SourceScenePO;
import com.pay.milipay.channel.mapper.ChannelCapabilityMapper;
import com.pay.milipay.channel.mapper.ChannelMapper;
import com.pay.milipay.channel.mapper.CostVersionMapper;
import com.pay.milipay.channel.mapper.SourceMapper;
import com.pay.milipay.channel.mapper.SourceSceneMapper;
import com.pay.milipay.contracts.channel.ChannelQueryApi;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

/**
 * 渠道只读契约实现，供 route/merchant 使用；不写交易表、不返回密钥/证书。
 * 成本与维护窗口的完整计算留给路由引擎，当前只返回基础快照。
 */
@Service
@ConditionalOnProperty(prefix = "pay.channel", name = "enabled", havingValue = "true")
public class ChannelQueryService implements ChannelQueryApi {

    private final ChannelMapper channelMapper;
    private final SourceMapper sourceMapper;
    private final SourceSceneMapper sceneMapper;
    private final ChannelCapabilityMapper capabilityMapper;
    private final CostVersionMapper costVersionMapper;

    public ChannelQueryService(ChannelMapper channelMapper, SourceMapper sourceMapper,
                               SourceSceneMapper sceneMapper,
                               ChannelCapabilityMapper capabilityMapper,
                               CostVersionMapper costVersionMapper) {
        this.channelMapper = channelMapper;
        this.sourceMapper = sourceMapper;
        this.sceneMapper = sceneMapper;
        this.capabilityMapper = capabilityMapper;
        this.costVersionMapper = costVersionMapper;
    }

    @Override
    public List<SourceSnapshot> availableSources(String tenantId, String channelCode, String scene) {
        QueryWrapper<SourcePO> query = new QueryWrapper<SourcePO>()
                .eq("channel_code", channelCode)
                .in("status", "EFFECTIVE", "WARNING");
        List<SourcePO> sources = sourceMapper.selectList(query);
        return sources.stream().map(source -> {
            Set<String> scenes = sceneMapper.selectList(new QueryWrapper<SourceScenePO>()
                            .eq("source_no", source.sourceNo).eq("opened", 1))
                    .stream().map(s -> s.sceneCode).collect(Collectors.toSet());
            Set<String> capabilities = capabilities(source.channelCode);
            // 成本快照由 route 侧按成本版本计算；此处只给基础额度/健康/场景。
            return new SourceSnapshot(source.sourceNo, source.channelCode, source.ownerTenantId,
                    source.status, source.remainQuota == null ? 0L : source.remainQuota,
                    0L, scenes, capabilities, source.healthScore == null ? 0 : source.healthScore);
        }).filter(s -> scene == null || s.scenes().contains(scene)).toList();
    }

    @Override
    public Set<String> capabilities(String channelCode) {
        return capabilityMapper.selectList(new QueryWrapper<ChannelCapabilityPO>()
                        .eq("channel_code", channelCode).eq("supported", 1))
                .stream().map(c -> c.sceneCode).collect(Collectors.toSet());
    }

    @Override
    public boolean routable(String channelCode) {
        ChannelPO channel = channelMapper.selectOne(new QueryWrapper<ChannelPO>()
                .eq("channel_code", channelCode).last("LIMIT 1"));
        return channel != null && "ONLINE".equals(channel.status);
    }

    @Override
    public Optional<CostSnapshot> currentCost(String channelCode, String sourceNo) {
        if (channelCode == null || channelCode.isBlank()) {
            return Optional.empty();
        }
        LocalDateTime now = LocalDateTime.now();
        QueryWrapper<CostVersionPO> query = new QueryWrapper<CostVersionPO>()
                .eq("channel_code", channelCode)
                .eq("status", "EFFECTIVE")
                .le("effective_from", now)
                .orderByDesc("effective_from").orderByDesc("id")
                .last("LIMIT 1");
        if (sourceNo != null && !sourceNo.isBlank()) {
            query.eq("source_no", sourceNo);
        }
        CostVersionPO po = costVersionMapper.selectOne(query);
        if (po == null) {
            return Optional.empty();
        }
        return Optional.of(new CostSnapshot(po.channelCode, po.sourceNo, po.versionNo,
                po.ownerTenantId, po.effectiveFrom));
    }

    @Override
    public boolean directExclusive(String channelCode, String sourceNo) {
        if (sourceNo != null && !sourceNo.isBlank()) {
            SourcePO source = sourceMapper.selectOne(new QueryWrapper<SourcePO>()
                    .eq("source_no", sourceNo).last("LIMIT 1"));
            return source != null && "DIRECT".equals(source.upstreamType);
        }
        ChannelPO channel = channelMapper.selectOne(new QueryWrapper<ChannelPO>()
                .eq("channel_code", channelCode).last("LIMIT 1"));
        return channel != null && "L0".equals(channel.coopLevel);
    }
}
