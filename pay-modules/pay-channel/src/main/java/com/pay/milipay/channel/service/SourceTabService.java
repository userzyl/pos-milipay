package com.pay.milipay.channel.service;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.pay.milipay.channel.entity.CostVersionPO;
import com.pay.milipay.channel.entity.SourceAppidPO;
import com.pay.milipay.channel.entity.SourceCapacityPO;
import com.pay.milipay.channel.entity.SourceHealthPO;
import com.pay.milipay.channel.entity.SourceParamPO;
import com.pay.milipay.channel.entity.SourceScenePO;
import com.pay.milipay.channel.mapper.CostVersionMapper;
import com.pay.milipay.channel.mapper.SourceAppidMapper;
import com.pay.milipay.channel.mapper.SourceCapacityMapper;
import com.pay.milipay.channel.mapper.SourceHealthMapper;
import com.pay.milipay.channel.mapper.SourceParamMapper;
import com.pay.milipay.channel.mapper.SourceSceneMapper;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

/**
 * 号源五页签：容量/场景/AppID/参数/健康 + 成本版本。
 * 参数只写不读：返回 keyTail，禁止回显密钥/证书原文；成本版本只增不改。
 */
@Service
@ConditionalOnProperty(prefix = "pay.channel", name = "enabled", havingValue = "true")
public class SourceTabService {

    public record CapacityCommand(Long id, String sourceNo, String ownerTenantId, Long singleLimit,
                                  Long dailyLimit, Long monthlyLimit, Integer tpsLimit,
                                  Integer warnThreshold, Long tempLimit, LocalDateTime tempExpireAt) {
    }

    public record SceneCommand(Long id, String sourceNo, String ownerTenantId, String sceneCode,
                               Integer opened, String receiptNo, LocalDateTime expireAt) {
    }

    public record AppidCommand(Long id, String sourceNo, String ownerTenantId, String spAppid,
                               String subAppid, String bindStatus) {
    }

    public record ParamCommand(Long id, String sourceNo, String ownerTenantId, String spMchNo,
                               String keyCipher, String keyTail, String certCipher,
                               LocalDateTime certExpireAt, String notifyUrl, Integer timeoutMs,
                               Integer retryTimes, String paramVersion) {
    }

    public record ParamView(String sourceNo, String spMchNo, String keyTail,
                            LocalDateTime certExpireAt, String notifyUrl, Integer timeoutMs,
                            Integer retryTimes, String paramVersion) {
    }

    public record CostCommand(Long id, String channelCode, String ownerTenantId, String sourceNo,
                              String versionNo, LocalDateTime effectiveFrom, String itemsJson,
                              String approvedBy, String visibleScope) {
    }

    private final SourceCapacityMapper capacityMapper;
    private final SourceSceneMapper sceneMapper;
    private final SourceAppidMapper appidMapper;
    private final SourceParamMapper paramMapper;
    private final SourceHealthMapper healthMapper;
    private final CostVersionMapper costMapper;

    public SourceTabService(SourceCapacityMapper capacityMapper, SourceSceneMapper sceneMapper,
                            SourceAppidMapper appidMapper, SourceParamMapper paramMapper,
                            SourceHealthMapper healthMapper, CostVersionMapper costMapper) {
        this.capacityMapper = capacityMapper;
        this.sceneMapper = sceneMapper;
        this.appidMapper = appidMapper;
        this.paramMapper = paramMapper;
        this.healthMapper = healthMapper;
        this.costMapper = costMapper;
    }

    public SourceCapacityPO capacity(String sourceNo) {
        return capacityMapper.selectOne(new QueryWrapper<SourceCapacityPO>().eq("source_no", sourceNo));
    }

    public void saveCapacity(CapacityCommand c) {
        SourceCapacityPO po = c.id() == null ? capacityMapper.selectOne(
                new QueryWrapper<SourceCapacityPO>().eq("source_no", c.sourceNo()))
                : capacityMapper.selectById(c.id());
        if (po == null) po = new SourceCapacityPO();
        po.sourceNo = c.sourceNo();
        po.ownerTenantId = c.ownerTenantId();
        po.singleLimit = c.singleLimit();
        po.dailyLimit = c.dailyLimit();
        po.monthlyLimit = c.monthlyLimit();
        po.tpsLimit = c.tpsLimit();
        po.warnThreshold = c.warnThreshold() == null ? 80 : c.warnThreshold();
        po.tempLimit = c.tempLimit();
        po.tempExpireAt = c.tempExpireAt();
        if (po.id == null) capacityMapper.insert(po); else capacityMapper.updateById(po);
    }

    public List<SourceScenePO> scenes(String sourceNo) {
        return sceneMapper.selectList(new QueryWrapper<SourceScenePO>()
                .eq("source_no", sourceNo).orderByAsc("scene_code"));
    }

    public void saveScene(SceneCommand c) {
        SourceScenePO po = c.id() == null ? new SourceScenePO() : sceneMapper.selectById(c.id());
        if (po == null) throw new IllegalArgumentException("scene not found");
        po.sourceNo = c.sourceNo();
        po.ownerTenantId = c.ownerTenantId();
        po.sceneCode = c.sceneCode();
        po.opened = c.opened();
        po.receiptNo = c.receiptNo();
        po.openedAt = c.opened() != null && c.opened() == 1 ? LocalDateTime.now() : po.openedAt;
        po.expireAt = c.expireAt();
        if (po.id == null) sceneMapper.insert(po); else sceneMapper.updateById(po);
    }

    public List<SourceAppidPO> appids(String sourceNo) {
        return appidMapper.selectList(new QueryWrapper<SourceAppidPO>().eq("source_no", sourceNo));
    }

    public void saveAppid(AppidCommand c) {
        SourceAppidPO po = c.id() == null ? new SourceAppidPO() : appidMapper.selectById(c.id());
        if (po == null) throw new IllegalArgumentException("appid not found");
        po.sourceNo = c.sourceNo();
        po.ownerTenantId = c.ownerTenantId();
        po.spAppid = c.spAppid();
        po.subAppid = c.subAppid();
        po.bindStatus = c.bindStatus();
        po.boundAt = LocalDateTime.now();
        if (po.id == null) appidMapper.insert(po); else appidMapper.updateById(po);
    }

    public ParamView param(String sourceNo) {
        SourceParamPO po = paramMapper.selectOne(new QueryWrapper<SourceParamPO>().eq("source_no", sourceNo));
        if (po == null) return null;
        return new ParamView(po.sourceNo, po.spMchNo, po.keyTail, po.certExpireAt,
                po.notifyUrl, po.timeoutMs, po.retryTimes, po.paramVersion);
    }

    public void saveParam(ParamCommand c) {
        SourceParamPO po = c.id() == null ? paramMapper.selectOne(
                new QueryWrapper<SourceParamPO>().eq("source_no", c.sourceNo()))
                : paramMapper.selectById(c.id());
        if (po == null) po = new SourceParamPO();
        po.sourceNo = c.sourceNo();
        po.ownerTenantId = c.ownerTenantId();
        po.spMchNo = c.spMchNo();
        po.keyCipher = c.keyCipher();
        po.keyTail = c.keyTail();
        po.certCipher = c.certCipher();
        po.certExpireAt = c.certExpireAt();
        po.notifyUrl = c.notifyUrl();
        po.timeoutMs = c.timeoutMs() == null ? 3000 : c.timeoutMs();
        po.retryTimes = c.retryTimes() == null ? 0 : c.retryTimes();
        po.paramVersion = c.paramVersion();
        if (po.id == null) paramMapper.insert(po); else paramMapper.updateById(po);
    }

    public List<SourceHealthPO> health(String sourceNo) {
        return healthMapper.selectList(new QueryWrapper<SourceHealthPO>()
                .eq("source_no", sourceNo).orderByDesc("stat_date").last("LIMIT 30"));
    }

    public List<CostVersionPO> costVersions(String sourceNo) {
        return costMapper.selectList(new QueryWrapper<CostVersionPO>()
                .eq("source_no", sourceNo).orderByDesc("effective_from"));
    }

    public void saveCost(CostCommand c) {
        CostVersionPO po = new CostVersionPO();
        po.channelCode = c.channelCode();
        po.ownerTenantId = c.ownerTenantId();
        po.sourceNo = c.sourceNo();
        po.versionNo = c.versionNo();
        po.effectiveFrom = c.effectiveFrom();
        po.itemsJson = c.itemsJson();
        po.approvedBy = c.approvedBy();
        po.visibleScope = c.visibleScope();
        po.status = "EFFECTIVE";
        costMapper.insert(po);
    }
}
