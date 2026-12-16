package com.pay.milipay.channel.service.impl;

import com.pay.milipay.channel.mapper.SourceReadinessMapper;
import com.pay.milipay.channel.repository.model.SourcePO;
import com.pay.milipay.channel.service.SourceReadinessService;
import java.util.ArrayList;
import java.util.List;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

/**
 * 号源就绪自检实现（M01）。只读巡检；缺项不自动修，交给运营/告警。
 */
@Service
@ConditionalOnProperty(prefix = "pay.channel", name = "enabled", havingValue = "true")
public class SourceReadinessServiceImpl implements SourceReadinessService {

    private final SourceReadinessMapper mapper;

    public SourceReadinessServiceImpl(SourceReadinessMapper mapper) {
        this.mapper = mapper;
    }

    @Override
    public List<ReadinessIssue> check() {
        List<ReadinessIssue> issues = new ArrayList<>();
        for (SourcePO source : mapper.selectEffectiveSources()) {
            List<String> missing = new ArrayList<>();
            collectMissing(source, missing);
            if (!missing.isEmpty()) {
                issues.add(new ReadinessIssue(source.sourceNo, source.channelCode, missing));
            }
        }
        return issues;
    }

    @Override
    public List<ReadinessIssue> checkSource(String sourceNo) {
        if (sourceNo == null || sourceNo.isBlank()) {
            return List.of();
        }
        SourcePO source = mapper.selectSourceByNo(sourceNo);
        if (source == null) {
            return List.of();
        }
        List<String> missing = new ArrayList<>();
        collectMissing(source, missing);
        if (missing.isEmpty()) {
            return List.of();
        }
        return List.of(new ReadinessIssue(source.sourceNo, source.channelCode, missing));
    }

    /** M01 缺项口径：权重 / 生效成本 / ACTIVE 凭证 / 能力矩阵支持行。 */
    private void collectMissing(SourcePO source, List<String> missing) {
        if (mapper.countEffectiveWeight(source.sourceNo) == 0) {
            missing.add("缺生效路由权重");
        }
        int effectiveCost = mapper.countEffectiveCost(source.channelCode, source.sourceNo);
        if (effectiveCost == 0) {
            missing.add("缺生效成本版本");
        } else if (effectiveCost > 1) {
            // M01：要求"唯一"生效成本版本；多条时路由侧拒绝加载，自检必须报出来。
            missing.add("生效成本版本不唯一（" + effectiveCost + " 条）");
        }
        if (mapper.countActiveCredential(source.sourceNo) == 0) {
            missing.add("缺 ACTIVE 凭证");
        }
        if (mapper.countSupportedCapability(source.channelCode) == 0) {
            missing.add("缺能力矩阵支持行");
        }
    }
}
