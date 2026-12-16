package com.pay.milipay.channel.service;

import com.pay.milipay.channel.repository.model.CategoryPO;
import com.pay.milipay.channel.repository.model.ChannelCapabilityPO;
import com.pay.milipay.channel.repository.model.ChannelMaintainWindowPO;
import com.pay.milipay.channel.repository.model.ChannelStatusMapPO;
import java.time.LocalDateTime;
import java.util.List;

public interface ChannelConfigService {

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
    public List<ChannelCapabilityPO> capabilities(String channelCode);
    public void saveCapability(CapabilityCommand c);
    public List<ChannelStatusMapPO> statusMap(String channelCode);
    public void saveStatusMap(StatusMapCommand c);
    public List<CategoryPO> categories();
    public void saveCategory(CategoryCommand c);
    public List<ChannelMaintainWindowPO> windows(String channelCode);
    public void saveWindow(WindowCommand c);
}
