package com.pay.milipay.channel.service;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.pay.milipay.channel.entity.ChannelPO;
import com.pay.milipay.channel.entity.SourceAppidPO;
import com.pay.milipay.channel.entity.SourceCapacityPO;
import com.pay.milipay.channel.entity.SourcePO;
import com.pay.milipay.channel.entity.SourceParamPO;
import com.pay.milipay.channel.entity.SourceScenePO;
import com.pay.milipay.channel.mapper.ChannelMapper;
import com.pay.milipay.channel.mapper.SourceAppidMapper;
import com.pay.milipay.channel.mapper.SourceCapacityMapper;
import com.pay.milipay.channel.mapper.SourceMapper;
import com.pay.milipay.channel.mapper.SourceParamMapper;
import com.pay.milipay.channel.mapper.SourceSceneMapper;
import com.pay.milipay.common.error.BizException;
import com.pay.milipay.common.error.CommonErrorCode;
import java.time.LocalDateTime;
import java.util.List;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

/**
 * 渠道/号源管理服务（P2-02 核心切片）。
 *
 * <p>上线校验：状态合法 + 四要素（容量/场景/AppID/接入参数）齐全；缺一拒绝上线。
 * 成本、路由决策不在此模块写；号源状态只由本服务写。</p>
 */
@Service
@ConditionalOnProperty(prefix = "pay.channel", name = "enabled", havingValue = "true")
public class ChannelAdminService {

    public record ChannelView(Long id, String channelCode, String channelName, String channelType,
                              String coopLevel, String status, Integer sortNo) {
    }

    public record SourceView(Long id, String sourceNo, String channelCode, String sourceName,
                             String ownerTenantId, String status, Long remainQuota, Integer healthScore) {
    }

    private final ChannelMapper channelMapper;
    private final SourceMapper sourceMapper;
    private final SourceCapacityMapper capacityMapper;
    private final SourceSceneMapper sceneMapper;
    private final SourceAppidMapper appidMapper;
    private final SourceParamMapper paramMapper;

    public ChannelAdminService(ChannelMapper channelMapper, SourceMapper sourceMapper,
                               SourceCapacityMapper capacityMapper, SourceSceneMapper sceneMapper,
                               SourceAppidMapper appidMapper, SourceParamMapper paramMapper) {
        this.channelMapper = channelMapper;
        this.sourceMapper = sourceMapper;
        this.capacityMapper = capacityMapper;
        this.sceneMapper = sceneMapper;
        this.appidMapper = appidMapper;
        this.paramMapper = paramMapper;
    }

    public List<ChannelView> channels() {
        return channelMapper.selectList(new QueryWrapper<ChannelPO>().orderByAsc("sort_no", "id"))
                .stream().map(c -> new ChannelView(c.id, c.channelCode, c.channelName, c.channelType,
                        c.coopLevel, c.status, c.sortNo)).toList();
    }

    public List<SourceView> sources(String channelCode) {
        QueryWrapper<SourcePO> query = new QueryWrapper<>();
        if (channelCode != null && !channelCode.isBlank()) query.eq("channel_code", channelCode);
        query.orderByAsc("id");
        return sourceMapper.selectList(query).stream()
                .map(s -> new SourceView(s.id, s.sourceNo, s.channelCode, s.sourceName,
                        s.ownerTenantId, s.status, s.remainQuota, s.healthScore)).toList();
    }

    /**
     * 修改号源状态。上线前必须四要素齐全，否则拒绝；状态迁移按 {@link SourceStatusRules}。
     * E 类资源写操作只允许平台管理端，租户归属由管理端令牌控制。
     */
    public SourceView changeStatus(String sourceNo, String targetStatus) {
        SourcePO source = sourceMapper.selectOne(new QueryWrapper<SourcePO>().eq("source_no", sourceNo));
        if (source == null) {
            throw new BizException(CommonErrorCode.RESOURCE_NOT_FOUND);
        }
        if (!SourceStatusRules.canTransition(source.status, targetStatus)) {
            throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION,
                    "号源状态不允许从 " + source.status + " 变为 " + targetStatus);
        }
        if ("EFFECTIVE".equals(targetStatus)) {
            requireFourElements(sourceNo);
        }
        source.status = targetStatus;
        if ("EFFECTIVE".equals(targetStatus)) {
            source.onlineAt = LocalDateTime.now();
        }
        sourceMapper.updateById(source);
        return new SourceView(source.id, source.sourceNo, source.channelCode, source.sourceName,
                source.ownerTenantId, source.status, source.remainQuota, source.healthScore);
    }

    private void requireFourElements(String sourceNo) {
        long capacity = capacityMapper.selectCount(new QueryWrapper<SourceCapacityPO>().eq("source_no", sourceNo));
        long scenes = sceneMapper.selectCount(new QueryWrapper<SourceScenePO>()
                .eq("source_no", sourceNo).eq("opened", 1));
        long appids = appidMapper.selectCount(new QueryWrapper<SourceAppidPO>()
                .eq("source_no", sourceNo).eq("bind_status", "BOUND"));
        long params = paramMapper.selectCount(new QueryWrapper<SourceParamPO>().eq("source_no", sourceNo));
        if (capacity == 0 || scenes == 0 || appids == 0 || params == 0) {
            throw new BizException(CommonErrorCode.PARAM_MISSING,
                    "号源上线四要素不完整（容量/场景/AppID/接入参数）");
        }
    }
}
