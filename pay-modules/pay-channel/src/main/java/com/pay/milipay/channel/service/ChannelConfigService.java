package com.pay.milipay.channel.service;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.pay.milipay.channel.entity.CategoryPO;
import com.pay.milipay.channel.entity.ChannelCapabilityPO;
import com.pay.milipay.channel.entity.ChannelMaintainWindowPO;
import com.pay.milipay.channel.entity.ChannelStatusMapPO;
import com.pay.milipay.channel.mapper.CategoryMapper;
import com.pay.milipay.channel.mapper.ChannelCapabilityMapper;
import com.pay.milipay.channel.mapper.ChannelMaintainWindowMapper;
import com.pay.milipay.channel.mapper.ChannelStatusMapMapper;
import java.time.LocalDateTime;
import java.util.List;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

/**
 * 渠道配置（能力矩阵、状态码映射、类目、维护窗口）。
 * 成本版本只增不改；状态码映射版本化；维护窗口阻断路由由 route 读取。
 */
@Service
@ConditionalOnProperty(prefix = "pay.channel", name = "enabled", havingValue = "true")
public class ChannelConfigService {

    public record CapabilityCommand(Long id, String channelCode, String sceneCode, Integer supported,
                                    String limitTier, String settleMode, String version,
                                    LocalDateTime effectiveFrom) {
    }

    public record StatusMapCommand(Long id, String channelCode, String rawCode, String platformStatus,
                                   Integer retryable, String mappedVersion, String reason,
                                   LocalDateTime effectiveFrom) {
    }

    public record CategoryCommand(Long id, String categoryCode, String categoryName, String mcc,
                                  String parentCode, Integer rateFloor, Integer rateCap,
                                  Long limitDaily, Integer forbidden, String status) {
    }

    public record WindowCommand(Long id, String channelCode, LocalDateTime windowStart,
                                LocalDateTime windowEnd, String scopeJson, String reason, String status) {
    }

    private final ChannelCapabilityMapper capabilityMapper;
    private final ChannelStatusMapMapper statusMapMapper;
    private final CategoryMapper categoryMapper;
    private final ChannelMaintainWindowMapper windowMapper;

    public ChannelConfigService(ChannelCapabilityMapper capabilityMapper,
                                ChannelStatusMapMapper statusMapMapper,
                                CategoryMapper categoryMapper,
                                ChannelMaintainWindowMapper windowMapper) {
        this.capabilityMapper = capabilityMapper;
        this.statusMapMapper = statusMapMapper;
        this.categoryMapper = categoryMapper;
        this.windowMapper = windowMapper;
    }

    public List<ChannelCapabilityPO> capabilities(String channelCode) {
        return capabilityMapper.selectList(new QueryWrapper<ChannelCapabilityPO>()
                .eq("channel_code", channelCode).orderByAsc("scene_code"));
    }

    public void saveCapability(CapabilityCommand c) {
        ChannelCapabilityPO po = c.id() == null ? new ChannelCapabilityPO()
                : capabilityMapper.selectById(c.id());
        if (po == null) throw new IllegalArgumentException("capability not found");
        po.channelCode = c.channelCode();
        po.sceneCode = c.sceneCode();
        po.supported = c.supported();
        po.limitTier = c.limitTier();
        po.settleMode = c.settleMode();
        po.version = c.version();
        po.effectiveFrom = c.effectiveFrom();
        if (po.id == null) capabilityMapper.insert(po); else capabilityMapper.updateById(po);
    }

    public List<ChannelStatusMapPO> statusMap(String channelCode) {
        return statusMapMapper.selectList(new QueryWrapper<ChannelStatusMapPO>()
                .eq("channel_code", channelCode).orderByAsc("raw_code"));
    }

    public void saveStatusMap(StatusMapCommand c) {
        ChannelStatusMapPO po = c.id() == null ? new ChannelStatusMapPO()
                : statusMapMapper.selectById(c.id());
        if (po == null) throw new IllegalArgumentException("status map not found");
        po.channelCode = c.channelCode();
        po.rawCode = c.rawCode();
        po.platformStatus = c.platformStatus();
        po.retryable = c.retryable();
        po.mappedVersion = c.mappedVersion();
        po.reason = c.reason();
        po.effectiveFrom = c.effectiveFrom();
        if (po.id == null) statusMapMapper.insert(po); else statusMapMapper.updateById(po);
    }

    public List<CategoryPO> categories() {
        return categoryMapper.selectList(new QueryWrapper<CategoryPO>().orderByAsc("category_code"));
    }

    public void saveCategory(CategoryCommand c) {
        CategoryPO po = c.id() == null ? new CategoryPO() : categoryMapper.selectById(c.id());
        if (po == null) throw new IllegalArgumentException("category not found");
        po.categoryCode = c.categoryCode();
        po.categoryName = c.categoryName();
        po.mcc = c.mcc();
        po.parentCode = c.parentCode();
        po.rateFloor = c.rateFloor();
        po.rateCap = c.rateCap();
        po.limitDaily = c.limitDaily();
        po.forbidden = c.forbidden();
        po.status = c.status();
        if (po.id == null) categoryMapper.insert(po); else categoryMapper.updateById(po);
    }

    public List<ChannelMaintainWindowPO> windows(String channelCode) {
        return windowMapper.selectList(new QueryWrapper<ChannelMaintainWindowPO>()
                .eq("channel_code", channelCode).orderByDesc("window_start"));
    }

    public void saveWindow(WindowCommand c) {
        ChannelMaintainWindowPO po = c.id() == null ? new ChannelMaintainWindowPO()
                : windowMapper.selectById(c.id());
        if (po == null) throw new IllegalArgumentException("window not found");
        po.channelCode = c.channelCode();
        po.windowStart = c.windowStart();
        po.windowEnd = c.windowEnd();
        po.scopeJson = c.scopeJson();
        po.reason = c.reason();
        po.status = c.status();
        if (po.id == null) windowMapper.insert(po); else windowMapper.updateById(po);
    }
}
