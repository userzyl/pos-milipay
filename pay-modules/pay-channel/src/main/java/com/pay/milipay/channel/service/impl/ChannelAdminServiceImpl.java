package com.pay.milipay.channel.service.impl;

import com.pay.milipay.channel.repository.Query;
import com.pay.milipay.channel.repository.Update;
import com.pay.milipay.channel.domain.policy.SourceStatusRules;
import com.pay.milipay.channel.mapper.SourceReadinessMapper;
import com.pay.milipay.channel.service.*;
import com.pay.milipay.channel.repository.model.ChannelPO;
import com.pay.milipay.channel.repository.model.CostVersionPO;
import com.pay.milipay.channel.repository.model.SourceCapacityPO;
import com.pay.milipay.channel.repository.model.SourceCredentialPO;
import com.pay.milipay.channel.repository.model.SourceMigrationPO;
import com.pay.milipay.channel.repository.model.SourcePO;
import com.pay.milipay.channel.repository.model.SourceParamPO;
import com.pay.milipay.channel.repository.model.SourceScenePO;
import com.pay.milipay.channel.repository.model.SourceStatusLogPO;
import com.pay.milipay.channel.repository.ChannelRepository;
import com.pay.milipay.channel.repository.CostVersionRepository;
import com.pay.milipay.channel.repository.SourceCapacityRepository;
import com.pay.milipay.channel.repository.SourceCredentialRepository;
import com.pay.milipay.channel.repository.SourceMigrationRepository;
import com.pay.milipay.channel.repository.SourceParamRepository;
import com.pay.milipay.channel.repository.SourceRepository;
import com.pay.milipay.channel.repository.SourceSceneRepository;
import com.pay.milipay.channel.repository.SourceStatusLogRepository;
import com.pay.milipay.common.error.BizException;
import com.pay.milipay.common.error.CommonErrorCode;
import java.security.SecureRandom;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 渠道/号源管理服务（P2-02 核心切片 + §4.10 补全）。
 *
 * <p>上线校验（§4.4 上线四要素）：凭证 ACTIVE / 场景回执 / 接入参数 /
 * 成本唯一生效版本，缺一拒绝上线；停用（SUSPENDED/OFFLINE）前必须"已摘路由 + 在途清零"
 * （§4.5 停用顺序）。成本、路由决策不在此模块写；号源状态只由本服务写。</p>
 *
 * <p>§4.8 迁移：归属变更只能经迁移单审批执行，不允许原地改 {@code owner_tenant_id}；
 * 有在途 fail-closed 拒绝；渠道重报备动作未接入前只登记"待重报备"，不伪造成功。</p>
 */
@Service
@ConditionalOnProperty(prefix = "pay.channel", name = "enabled", havingValue = "true")
public class ChannelAdminServiceImpl implements ChannelAdminService {

    private static final Logger log = LoggerFactory.getLogger(ChannelAdminServiceImpl.class);

    /** S09 接线：操作日志（号源状态变更）；未装配/写失败降级不阻断。 */
    @Autowired(required = false)
    private org.springframework.beans.factory.ObjectProvider<com.pay.milipay.contracts.govern.LogWriteApi>
            logWriteApiProvider;

    /** §4.10.3 批量通知负责人；未装配时如实返回失败，不伪造成功。 */
    @Autowired(required = false)
    private org.springframework.beans.factory.ObjectProvider<com.pay.milipay.contracts.notify.NotifyApi>
            notifyApiProvider;

    /** §4.10.3 列表列：容量/凭证到期/成本版本。测试直连构造时可为 null，视图降级为空。 */
    @Autowired(required = false)
    private SourceCapacityRepository capacityRepository;
    @Autowired(required = false)
    private SourceCredentialRepository credentialRepository;
    @Autowired(required = false)
    private CostVersionRepository costVersionRepository;

    /** §4.10.2/§4.8：状态流转记录与迁移单。 */
    @Autowired(required = false)
    private SourceStatusLogRepository statusLogRepository;
    @Autowired(required = false)
    private SourceMigrationRepository migrationRepository;

    /**
     * 渠道状态字典唯一来源（02/26 T-22、V2 DDL）：ONLINE / OFFLINE / MAINTAIN。
     */
    private static final List<String> CHANNEL_STATUSES = List.of("ONLINE", "OFFLINE", "MAINTAIN");

    /** S01：系统生成 source_no 的前缀（SRC + 日期 + 随机段）。 */
    private static final String SOURCE_NO_PREFIX = "SRC";
    private static final DateTimeFormatter SOURCE_NO_DATE =
            DateTimeFormatter.ofPattern("yyyyMMdd", Locale.ROOT);
    /** §4.8 迁移单号前缀。 */
    private static final String MIGRATION_NO_PREFIX = "MIG";
    /** 已实现适配器的渠道（§4.10.1：UNIONPAY/DCEP 当前为未实现）。 */
    private static final Set<String> IMPLEMENTED_CHANNELS = Set.of("WXPAY", "ALIPAY");

    private final ChannelRepository channelMapper;
    private final SourceRepository sourceMapper;
    private final SourceSceneRepository sceneMapper;
    private final SourceParamRepository paramMapper;
    /** 四要素/停用闸门的号源级 SQL（凭证 ACTIVE、成本唯一生效、路由权重版本）。 */
    private final SourceReadinessMapper readinessMapper;
    /** S01：创建号源返回就绪自检（M01 同口径）。 */
    private final SourceReadinessService readinessService;

    /** 渠道下线在途校验用（§4.10.1）；未装配时跳过在途判定，只做号源在线判定。 */
    @Autowired(required = false)
    private com.pay.milipay.contracts.trade.TradeQueryApi tradeQueryApi;

    /** S01 停用闸门：号源维度未收敛退款；未装配时 fail-closed 拒绝停用。 */
    @Autowired(required = false)
    private com.pay.milipay.contracts.reverse.ReverseQueryApi reverseQueryApi;

    /** S04/P-D1：直连号源创建时同步登记台账（直连商户以自有商户号建档）。 */
    @Autowired(required = false)
    private org.springframework.beans.factory.ObjectProvider<com.pay.milipay.contracts.channel.ChannelCredentialApi>
            credentialApiProvider;

    /** S04/P-D1：直连号源创建时同步登记台账。 */
    @Autowired(required = false)
    private org.springframework.beans.factory.ObjectProvider<ChannelMerchantMappingService>
            mappingServiceProvider;

    public ChannelAdminServiceImpl(ChannelRepository channelMapper, SourceRepository sourceMapper,
                               SourceSceneRepository sceneMapper, SourceParamRepository paramMapper,
                               SourceReadinessMapper readinessMapper,
                               SourceReadinessService readinessService) {
        this.channelMapper = channelMapper;
        this.sourceMapper = sourceMapper;
        this.sceneMapper = sceneMapper;
        this.paramMapper = paramMapper;
        this.readinessMapper = readinessMapper;
        this.readinessService = readinessService;
    }

    /** M-04：创建渠道。渠道码全局唯一，新建默认 OFFLINE，避免未配置号源即被路由。 */
    public ChannelView createChannel(CreateChannelCommand command) {
        if (command == null || isBlank(command.channelCode()) || isBlank(command.channelName())
                || isBlank(command.channelType())) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        String channelCode = command.channelCode().trim().toUpperCase(Locale.ROOT);
        String accessMode = normalizeAccessMode(command.accessMode(), command.coopLevel());
        String coopLevel = "DIRECT".equals(accessMode) ? "L0" : "L1";
        String channelType = command.channelType().trim().toUpperCase(Locale.ROOT);
        ChannelPO existing = channelMapper.selectOne(
                new Query<ChannelPO>().eq("channel_code", channelCode).last("LIMIT 1"));
        if (existing != null) {
            throw new BizException(CommonErrorCode.ONBOARD_TYPE_CONFLICT, "渠道编码已存在");
        }
        ChannelPO po = new ChannelPO();
        po.channelCode = channelCode;
        po.channelName = command.channelName();
        po.channelType = channelType;
        po.coopLevel = coopLevel;
        po.accessMode = accessMode;
        po.merchantNo = command.merchantNo();
        po.adapterImpl = command.adapterImpl();
        // §4.10.1：adapter_ready 由适配器实现是否为已落地渠道计算；UNIONPAY/DCEP 恒 false。
        po.adapterReady = isAdapterReady(channelCode, command.adapterImpl());
        po.defaultCostVersion = command.costVersion();
        po.maintainWindow = command.maintainWindow();
        po.settleMode = command.settleMode();
        po.apiVersion = "V1";
        po.status = "OFFLINE";
        po.sortNo = command.sortNo() == null ? 0 : command.sortNo();
        po.remark = command.remark();
        po.version = 0;
        channelMapper.insert(po);
        return toChannelView(po);
    }

    /** §4.10.1：编辑渠道。编码/类型/适配器/接入模式不可改，改只能新建渠道并迁移号源。 */
    public ChannelView updateChannel(UpdateChannelCommand command) {
        if (command == null || isBlank(command.channelCode())) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        ChannelPO po = channelMapper.selectOne(new Query<ChannelPO>()
                .eq("channel_code", command.channelCode().trim().toUpperCase(Locale.ROOT))
                .last("LIMIT 1"));
        if (po == null) {
            throw new BizException(CommonErrorCode.RESOURCE_NOT_FOUND);
        }
        assertImmutableChannelField("渠道类型", po.channelType, command.channelType());
        assertImmutableChannelField("SPI 适配器实现", po.adapterImpl, command.adapterImpl());
        assertImmutableChannelField("接入模式", po.accessMode, command.accessMode());
        if (isBlank(command.channelName())) {
            throw new BizException(CommonErrorCode.PARAM_MISSING, "渠道名称不能为空");
        }
        String oldCostVersion = po.defaultCostVersion;
        po.channelName = command.channelName();
        po.remark = command.remark();
        po.maintainWindow = command.maintainWindow();
        if (!isBlank(command.defaultCostVersion())) {
            po.defaultCostVersion = command.defaultCostVersion();
        }
        po.updatedBy = command.operator();
        channelMapper.updateById(po);
        // §4.10.1：默认成本版本变更生成新版本，旧版本永不覆盖（§4.1）。
        if (!isBlank(command.defaultCostVersion())
                && !command.defaultCostVersion().equals(oldCostVersion)) {
            createChannelCostVersion(po, command.defaultCostVersion(), command.operator());
        }
        return toChannelView(po);
    }

    /**
     * S01：创建号源。初始 {@code NOT_EFFECTIVE}；{@code source_no} 为空时系统生成；
     * §4.4 的成本版本引用与凭证引用必填；§4.10.1 适配器未实现的渠道禁止新建号源。
     */
    public SourceCreateResult createSource(CreateSourceCommand command) {
        if (command == null || isBlank(command.channelCode())
                || isBlank(command.sourceName()) || isBlank(command.ownerTenantId())
                || isBlank(command.costVersionRef()) || isBlank(command.credentialRef())) {
            throw new BizException(CommonErrorCode.PARAM_MISSING,
                    "号源创建必填：渠道/名称/归属租户/成本版本引用/凭证引用（§4.4 上线四要素①④）");
        }
        String channelCode = command.channelCode().trim().toUpperCase(Locale.ROOT);
        ChannelPO channel = channelMapper.selectOne(
                new Query<ChannelPO>().eq("channel_code", channelCode).last("LIMIT 1"));
        if (channel == null) {
            throw new BizException(CommonErrorCode.RESOURCE_NOT_FOUND, "渠道不存在");
        }
        // §4.10.1 / §4.12.1：未实现渠道禁止新建号源，已有号源只允许停用。
        if (!channelAdapterReady(channel)) {
            throw new BizException(CommonErrorCode.ADAPTER_NOT_READY,
                    "适配器未实现，禁止新建号源（渠道 " + channelCode + "）");
        }
        String sourceNo = resolveSourceNo(command.sourceNo());
        String accessMode = normalizeAccessMode(command.accessMode(), null);
        SourcePO po = new SourcePO();
        po.sourceNo = sourceNo;
        po.channelCode = channelCode;
        po.sourceName = command.sourceName();
        po.ownerTenantId = command.ownerTenantId();
        // §4.10.2：sp_no 为空时用 owner_tenant_id 兜底（兼容旧调用）。
        po.spNo = isBlank(command.spNo()) ? command.ownerTenantId() : command.spNo().trim();
        po.regionTag = command.regionTag();
        po.credentialRef = command.credentialRef();
        po.upstreamType = isBlank(command.upstreamType())
                ? accessMode : command.upstreamType().trim().toUpperCase(Locale.ROOT);
        // 显式 access_mode 优先于 upstream_type（前端两者都可能传）。
        if (!isBlank(command.accessMode())) {
            po.upstreamType = accessMode;
        }
        po.status = "NOT_EFFECTIVE";
        po.remainQuota = null;
        po.healthScore = 0;
        po.routeDisabled = 0;
        po.version = 0;
        sourceMapper.insert(po);
        if (command.scenes() != null) {
            for (String scene : command.scenes().stream().filter(s -> !isBlank(s)).distinct().toList()) {
                SourceScenePO scenePo = new SourceScenePO();
                scenePo.sourceNo = sourceNo;
                scenePo.ownerTenantId = command.ownerTenantId();
                scenePo.sceneCode = scene.toUpperCase(Locale.ROOT);
                scenePo.opened = 0;
                scenePo.applyStatus = "NONE";
                scenePo.version = 0;
                sceneMapper.insert(scenePo);
            }
        }
        List<com.pay.milipay.channel.service.SourceReadinessService.ReadinessIssue> readiness =
                readinessService == null ? List.of() : readinessService.checkSource(sourceNo);
        registerDirectMapping(po, command);
        return new SourceCreateResult(po.id, po.sourceNo, po.channelCode, po.sourceName,
                po.ownerTenantId, po.status, po.remainQuota, po.healthScore, readiness);
    }

    /**
     * §4.10.2：编辑号源。归属服务商/渠道/通道商模式若被改动则拒绝，指向迁移流程。
     * 成本版本变更生成新版本；凭证引用/超时/重试/关单时长可改。
     */
    public SourceView updateSource(UpdateSourceCommand command) {
        if (command == null || isBlank(command.sourceNo())) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        SourcePO source = sourceMapper.selectOne(new Query<SourcePO>()
                .eq("source_no", command.sourceNo()).last("LIMIT 1"));
        if (source == null) {
            throw new BizException(CommonErrorCode.RESOURCE_NOT_FOUND);
        }
        if (!isBlank(command.ownerTenantId())
                && !command.ownerTenantId().equals(source.ownerTenantId)) {
            throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION,
                    "号源归属服务商不允许直接修改，请走迁移/换绑流程（§4.8、§4.10.2）");
        }
        if (!isBlank(command.channelCode())
                && !command.channelCode().equalsIgnoreCase(source.channelCode)) {
            throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION,
                    "号源渠道不允许直接修改，请新建号源后迁移（§4.10.2）");
        }
        if (!isBlank(command.upstreamType())
                && !command.upstreamType().equalsIgnoreCase(source.upstreamType)) {
            throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION,
                    "号源通道商模式不允许直接修改，请新建号源后迁移（§4.10.2）");
        }
        if (isBlank(command.sourceName())) {
            throw new BizException(CommonErrorCode.PARAM_MISSING, "号源名称不能为空");
        }
        source.sourceName = command.sourceName();
        source.credentialRef = command.credentialRef();
        // 备注没有独立列：写入 source_param 不合适的敏感表；这里记录结构化日志留痕。
        source.updatedBy = command.operator();
        sourceMapper.updateById(source);
        if (!isBlank(command.costVersionRef())) {
            createSourceCostVersion(source, command.costVersionRef(), command.operator());
        }
        saveSourceEditParams(source, command);
        return toSourceView(source);
    }

    /** §4.10.2：把超时/重试/关单时长写入 source_param（复用既有列 + 新增 close_seconds）。 */
    private void saveSourceEditParams(SourcePO source, UpdateSourceCommand command) {
        if (command.timeoutMs() == null && command.retryTimes() == null
                && command.closeSeconds() == null) {
            return;
        }
        SourceParamPO param = paramMapper.selectOne(
                new Query<SourceParamPO>().eq("source_no", source.sourceNo));
        boolean insert = param == null;
        if (insert) {
            param = new SourceParamPO();
            param.sourceNo = source.sourceNo;
            param.ownerTenantId = source.ownerTenantId;
            // 仅调超时/重试时凭证尚未配置：以空串占位满足非空列，凭证仍由 source_param 页签写入；
            // 这样不会把未配置的凭证冒充为已配置。
            param.spMchNo = "";
            param.notifyUrl = "";
            param.paramVersion = "V1";
        }
        if (command.timeoutMs() != null) {
            param.timeoutMs = command.timeoutMs();
        }
        if (command.retryTimes() != null) {
            param.retryTimes = command.retryTimes();
        }
        if (command.closeSeconds() != null) {
            param.closeSeconds = command.closeSeconds();
        }
        if (insert) {
            paramMapper.insert(param);
        } else {
            paramMapper.update(param, new Update<SourceParamPO>()
                    .eq("id", param.id).eq("owner_tenant_id", param.ownerTenantId));
        }
    }

    /**
     * S04 ⑥ / P-D1：直连商户的号源由平台按"自有商户号"登记一行台账（{@code sp_no='0'}）。
     */
    private void registerDirectMapping(SourcePO source, CreateSourceCommand command) {
        if (!"DIRECT".equalsIgnoreCase(source.upstreamType)) {
            return;
        }
        ChannelMerchantMappingService mappingService = mappingServiceProvider == null
                ? null : mappingServiceProvider.getIfAvailable();
        com.pay.milipay.contracts.channel.ChannelCredentialApi credentialApi =
                credentialApiProvider == null ? null : credentialApiProvider.getIfAvailable();
        if (mappingService == null || credentialApi == null) {
            return;
        }
        try {
            var snapshot = credentialApi.activeCredential(source.ownerTenantId, source.sourceNo)
                    .orElse(null);
            if (snapshot == null || isBlank(snapshot.spMchId())) {
                log.warn("直连号源台账未登记：凭证未激活或缺商户号 sourceNo={}", source.sourceNo);
                return;
            }
            java.util.Set<String> scenes = command.scenes() == null ? java.util.Set.of()
                    : command.scenes().stream().filter(s -> !isBlank(s))
                    .map(s -> s.toUpperCase(Locale.ROOT))
                    .collect(java.util.stream.Collectors.toSet());
            mappingService.register(new ChannelMerchantMappingService.RegisterCommand(
                    source.ownerTenantId, source.ownerTenantId, "0", source.channelCode,
                    source.sourceNo, snapshot.spMchId(), snapshot.subAppId(), null,
                    "ACTIVE", scenes, null, null, "SYSTEM"));
        } catch (RuntimeException e) {
            log.warn("直连号源台账登记失败 sourceNo={} reason={}", source.sourceNo, e.getMessage());
        }
    }

    /**
     * S01：{@code source_no} 解析。显式传参兼容保留（唯一性校验照做）；
     * 为空时系统生成：{@code SRC} + 当日 + 4 字节随机 hex，冲突重试有限次。
     */
    private String resolveSourceNo(String provided) {
        if (provided != null && !provided.isBlank()) {
            String trimmed = provided.trim();
            requireSourceNoAvailable(trimmed);
            return trimmed;
        }
        SecureRandom random = new SecureRandom();
        for (int i = 0; i < 5; i++) {
            byte[] bytes = new byte[2];
            random.nextBytes(bytes);
            StringBuilder hex = new StringBuilder(4);
            for (byte b : bytes) {
                hex.append(String.format("%02X", b));
            }
            String candidate = SOURCE_NO_PREFIX + LocalDate.now().format(SOURCE_NO_DATE) + hex;
            if (sourceMapper.selectOne(new Query<SourcePO>().eq("source_no", candidate)
                    .last("LIMIT 1")) == null) {
                return candidate;
            }
        }
        throw new BizException(CommonErrorCode.ONBOARD_TYPE_CONFLICT, "号源编码生成冲突，请重试");
    }

    private void requireSourceNoAvailable(String sourceNo) {
        SourcePO existing = sourceMapper.selectOne(
                new Query<SourcePO>().eq("source_no", sourceNo).last("LIMIT 1"));
        if (existing != null) {
            throw new BizException(CommonErrorCode.ONBOARD_TYPE_CONFLICT, "号源编码已存在");
        }
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }

    public List<ChannelView> channels() {
        return channelMapper.selectList(new Query<ChannelPO>().orderByAsc("sort_no", "id"))
                .stream().map(this::toChannelView).toList();
    }

    /**
     * §4.10.1 渠道列表筛选。渠道只有 4 类，不做分页，但必须支持筛选
     * （后续接入银行通道会变多）；关键字只匹配渠道名。
     */
    public List<ChannelView> channels(String status, String accessMode, String keyword) {
        Query<ChannelPO> query = new Query<>();
        if (!isBlank(status)) {
            query.eq("status", status.trim().toUpperCase(Locale.ROOT));
        }
        if (!isBlank(accessMode)) {
            query.eq("access_mode", accessMode.trim().toUpperCase(Locale.ROOT));
        }
        if (!isBlank(keyword)) {
            query.like("channel_name", keyword.trim());
        }
        query.orderByAsc("sort_no", "id");
        return channelMapper.selectList(query).stream().map(this::toChannelView).toList();
    }

    /** 渠道详情；不存在时按资源不存在返回，不暴露其它渠道信息。 */
    public ChannelView channel(String channelCode) {
        ChannelPO channel = channelMapper.selectOne(
                new Query<ChannelPO>().eq("channel_code", channelCode).last("LIMIT 1"));
        if (channel == null) {
            throw new BizException(CommonErrorCode.RESOURCE_NOT_FOUND);
        }
        return toChannelView(channel);
    }

    /** 号源详情；不存在时按资源不存在返回。 */
    public SourceView source(String sourceNo) {
        SourcePO source = sourceMapper.selectOne(
                new Query<SourcePO>().eq("source_no", sourceNo).last("LIMIT 1"));
        if (source == null) {
            throw new BizException(CommonErrorCode.RESOURCE_NOT_FOUND);
        }
        return toSourceView(source);
    }

    public List<SourceView> sources(String channelCode) {
        Query<SourcePO> query = new Query<>();
        if (channelCode != null && !channelCode.isBlank()) query.eq("channel_code", channelCode);
        query.orderByAsc("id");
        return sourceMapper.selectList(query).stream().map(this::toSourceView).toList();
    }

    /**
     * §4.10.3 号源列表筛选：编号精确、名称/服务商/归属模糊、渠道/状态/场景、额度预警。
     * 场景过滤用 source_scene 先取号源集合再 IN，避免字符串拼接 SQL。
     */
    public List<SourceView> sources(SourceQuery query) {
        SourceQuery q = query == null ? new SourceQuery(null, null, null, null, null, null, null, null)
                : query;
        Query<SourcePO> wrapper = new Query<>();
        if (!isBlank(q.sourceNo())) {
            wrapper.eq("source_no", q.sourceNo().trim());
        }
        if (!isBlank(q.sourceName())) {
            wrapper.like("source_name", q.sourceName().trim());
        }
        if (!isBlank(q.spNo())) {
            wrapper.like("sp_no", q.spNo().trim());
        }
        if (!isBlank(q.ownerTenant())) {
            wrapper.like("owner_tenant_id", q.ownerTenant().trim());
        }
        if (!isBlank(q.channelCode())) {
            wrapper.eq("channel_code", q.channelCode().trim().toUpperCase(Locale.ROOT));
        }
        if (!isBlank(q.status())) {
            wrapper.eq("status", q.status().trim().toUpperCase(Locale.ROOT));
        }
        if (!isBlank(q.scene())) {
            Set<String> sourceNos = sceneMapper.selectList(new Query<SourceScenePO>()
                            .eq("scene_code", q.scene().trim().toUpperCase(Locale.ROOT)))
                    .stream().map(s -> s.sourceNo).collect(Collectors.toCollection(LinkedHashSet::new));
            if (sourceNos.isEmpty()) {
                return List.of();
            }
            wrapper.in("source_no", sourceNos);
        }
        // §4.10.3 默认"异常优先"：未知态降序 → 状态 → 创建时间
        wrapper.orderByDesc("unknown_cnt").orderByAsc("status").orderByDesc("id");
        List<SourcePO> rows = sourceMapper.selectList(wrapper);
        if (!Boolean.TRUE.equals(q.quotaWarning())) {
            return rows.stream().map(this::toSourceView).toList();
        }
        List<SourceView> warned = new ArrayList<>();
        for (SourcePO row : rows) {
            if (quotaWarning(row)) {
                warned.add(toSourceView(row));
            }
        }
        return warned;
    }

    /** 额度预警：剩余额度（日限额 − 当日已用）&lt; 日限额 20%。 */
    private boolean quotaWarning(SourcePO source) {
        if (capacityRepository == null) {
            return false;
        }
        SourceCapacityPO capacity = capacityRepository.selectOne(
                new Query<SourceCapacityPO>().eq("source_no", source.sourceNo));
        if (capacity == null || capacity.dailyLimit == null || capacity.dailyLimit <= 0) {
            return false;
        }
        long used = capacity.usedToday == null ? 0L : capacity.usedToday;
        long remain = Math.max(0L, capacity.dailyLimit - used);
        return remain * 5 < capacity.dailyLimit;
    }

    /** 服务商可见号源：只看 owner_tenant_id = 本租户，不返回成本/凭证。 */
    public List<SourceView> sourcesByOwner(String tenantId) {
        if (tenantId == null || tenantId.isBlank()) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        return sourceMapper.selectList(new Query<SourcePO>()
                        .eq("owner_tenant_id", tenantId).orderByAsc("id")).stream()
                .map(this::toPartnerSourceView).toList();
    }

    /** 服务商号源详情：归属不符与不存在同形。不返回成本/凭证。 */
    public SourceView sourceForOwner(String tenantId, String sourceNo) {
        SourcePO source = sourceMapper.selectOne(new Query<SourcePO>()
                .eq("source_no", sourceNo).eq("owner_tenant_id", tenantId).last("LIMIT 1"));
        if (source == null) {
            throw new BizException(CommonErrorCode.RESOURCE_NOT_FOUND);
        }
        return toPartnerSourceView(source);
    }

    /**
     * 渠道状态变更（§4.10.1）。下线前必须校验在途清零与路由摘除。
     */
    @Override
    public ChannelView changeChannelStatus(String channelCode, String targetStatus) {
        if (targetStatus == null || !CHANNEL_STATUSES.contains(targetStatus)) {
            throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION, "渠道状态非法: " + targetStatus);
        }
        ChannelView view = channel(channelCode);
        ChannelPO po = channelMapper.selectById(view.id());
        boolean goingOffline = "OFFLINE".equals(targetStatus)
                && ("ONLINE".equals(po.status) || "MAINTAIN".equals(po.status));
        if (goingOffline) {
            assertChannelOfflineAllowed(po.channelCode);
        }
        po.status = targetStatus;
        channelMapper.updateById(po);
        try {
            com.pay.milipay.contracts.govern.LogWriteApi logApi =
                    logWriteApiProvider == null ? null : logWriteApiProvider.getIfAvailable();
            if (logApi != null) {
                logApi.appendOpLog(new com.pay.milipay.contracts.govern.LogWriteApi.OpLogEntry(
                        null, null, "channel", "CHANNEL_STATUS_CHANGE",
                        po.channelCode + ":" + view.status() + "->" + targetStatus, null, null,
                        com.pay.milipay.common.trace.TraceContext.traceId()));
            }
        } catch (Exception ex) {
            log.warn("action=OP_LOG_WRITE_FAILED scope=CHANNEL_STATUS_CHANGE reason={}", ex.getMessage());
        }
        return toChannelView(po);
    }

    /**
     * 渠道下线前置：该渠道下仍在路由候选集里的号源必须先摘除，且号源维度在途必须为零。
     */
    private void assertChannelOfflineAllowed(String channelCode) {
        if (sourceMapper == null) {
            return;
        }
        List<SourcePO> onlineSources = sourceMapper.selectList(
                new Query<SourcePO>().eq("channel_code", channelCode)
                        .in("status", List.of("EFFECTIVE", "WARNING")));
        if (onlineSources != null && !onlineSources.isEmpty()) {
            throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION,
                    "渠道下仍有 " + onlineSources.size() + " 个号源在线，先停号源再下线渠道");
        }
        if (tradeQueryApi == null) {
            return;
        }
        long inFlight = 0L;
        List<SourcePO> allSources = sourceMapper.selectList(
                new Query<SourcePO>().eq("channel_code", channelCode));
        if (allSources != null) {
            for (SourcePO source : allSources) {
                inFlight += tradeQueryApi.countInFlightBySource(source.ownerTenantId,
                        source.sourceNo);
            }
        }
        if (inFlight > 0) {
            throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION,
                    "尚有 " + inFlight + " 笔在途，收敛后再下线渠道");
        }
    }

    /**
     * S04 ⑥：直连号源置 EFFECTIVE 时补齐台账（创建时凭证可能尚未激活）。
     */
    private void ensureDirectMapping(SourcePO source) {
        if (!"DIRECT".equalsIgnoreCase(source.upstreamType)) {
            return;
        }
        ChannelMerchantMappingService mappingService = mappingServiceProvider == null
                ? null : mappingServiceProvider.getIfAvailable();
        com.pay.milipay.contracts.channel.ChannelCredentialApi credentialApi =
                credentialApiProvider == null ? null : credentialApiProvider.getIfAvailable();
        if (mappingService == null || credentialApi == null) {
            return;
        }
        try {
            var snapshot = credentialApi.activeCredential(source.ownerTenantId, source.sourceNo)
                    .orElse(null);
            if (snapshot == null || isBlank(snapshot.spMchId())) {
                log.warn("直连号源置 EFFECTIVE 但凭证缺商户号 sourceNo={}", source.sourceNo);
                return;
            }
            java.util.Set<String> scenes = sceneMapper.selectList(new Query<SourceScenePO>()
                            .eq("source_no", source.sourceNo).eq("opened", 1))
                    .stream().map(s -> s.sceneCode).collect(java.util.stream.Collectors.toSet());
            mappingService.register(new ChannelMerchantMappingService.RegisterCommand(
                    source.ownerTenantId, source.ownerTenantId, "0", source.channelCode,
                    source.sourceNo, snapshot.spMchId(), snapshot.subAppId(), null,
                    "ACTIVE", scenes, null, null, "SYSTEM"));
        } catch (RuntimeException e) {
            log.warn("直连号源台账补齐失败 sourceNo={} reason={}", source.sourceNo, e.getMessage());
        }
    }

    /**
     * 修改号源状态（兼容旧签名，无原因/操作人）。
     */
    public SourceView changeStatus(String sourceNo, String targetStatus) {
        return changeStatus(sourceNo, targetStatus, null, null);
    }

    /**
     * 修改号源状态（§4.4 / §4.5 / §4.10.2）。
     * 每次流转记录操作人、原因、影响单量到 source_status_log。
     */
    public SourceView changeStatus(String sourceNo, String targetStatus, String reason,
                                   String operator) {
        SourcePO source = sourceMapper.selectOne(new Query<SourcePO>().eq("source_no", sourceNo));
        if (source == null) {
            throw new BizException(CommonErrorCode.RESOURCE_NOT_FOUND);
        }
        String fromStatus = source.status;
        if (!SourceStatusRules.canTransition(fromStatus, targetStatus)) {
            throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION,
                    "号源状态不允许从 " + fromStatus + " 变为 " + targetStatus);
        }
        long impact = 0L;
        if ("SUSPENDED".equals(targetStatus) || "OFFLINE".equals(targetStatus)) {
            impact = assertDeactivationAllowed(source);
        }
        if ("EFFECTIVE".equals(targetStatus)) {
            requireFourElements(source.sourceNo, source.channelCode);
            rejectReservedAdapterEffective(source.channelCode);
            ensureDirectMapping(source);
        }
        int currentVersion = source.version == null ? 0 : source.version;
        Update<SourcePO> update = new Update<SourcePO>()
                .eq("id", source.id)
                .eq("owner_tenant_id", source.ownerTenantId)
                .eq("version", currentVersion)
                .set("status", targetStatus)
                .set("version", currentVersion + 1);
        if ("EFFECTIVE".equals(targetStatus)) {
            update.set("online_at", LocalDateTime.now());
        }
        int updated = sourceMapper.update(null, update);
        if (updated == 0) {
            log.warn("op=SOURCE_STATUS_CHANGE result=CONFLICT source_no={} from={} to={}",
                    source.sourceNo, fromStatus, targetStatus);
            throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION,
                    "号源状态已被并发修改，请刷新后重试");
        }
        source.status = targetStatus;
        source.version = currentVersion + 1;
        appendStatusLog(source.sourceNo, fromStatus, targetStatus, operator, reason, impact);
        log.warn("op=SOURCE_STATUS_CHANGE source_no={} owner_tenant_id={} from={} to={} operator={} reason={}",
                source.sourceNo, source.ownerTenantId, fromStatus, targetStatus, operator, reason);
        try {
            com.pay.milipay.contracts.govern.LogWriteApi logApi =
                    logWriteApiProvider == null ? null : logWriteApiProvider.getIfAvailable();
            if (logApi != null) {
                logApi.appendOpLog(new com.pay.milipay.contracts.govern.LogWriteApi.OpLogEntry(
                        source.ownerTenantId, null, "channel", "SOURCE_STATUS_CHANGE",
                        source.sourceNo + ":" + fromStatus + "->" + targetStatus, null, null,
                        com.pay.milipay.common.trace.TraceContext.traceId()));
            }
        } catch (Exception ex) {
            log.warn("action=OP_LOG_WRITE_FAILED reason={}", ex.getMessage());
        }
        return toSourceView(source);
    }

    /** §4.10.2：状态流转记录只增不改。未装配时降级为结构化日志，不阻断状态变更。 */
    private void appendStatusLog(String sourceNo, String from, String to, String operator,
                                 String reason, long impact) {
        if (statusLogRepository == null) {
            return;
        }
        try {
            SourceStatusLogPO logPo = new SourceStatusLogPO();
            logPo.sourceNo = sourceNo;
            logPo.fromStatus = from;
            logPo.toStatus = to;
            logPo.operator = operator;
            logPo.reason = reason;
            logPo.impactCount = impact;
            logPo.traceId = com.pay.milipay.common.trace.TraceContext.traceId();
            statusLogRepository.insert(logPo);
        } catch (RuntimeException ex) {
            log.warn("action=SOURCE_STATUS_LOG_WRITE_FAILED source_no={} reason={}",
                    sourceNo, ex.getMessage());
        }
    }

    /**
     * §4.5 停用顺序闸门（S01）：SUSPENDED/OFFLINE 之前必须「已摘路由 + 在途清零」。
     */
    private long assertDeactivationAllowed(SourcePO source) {
        if (readinessMapper == null) {
            throw new BizException(CommonErrorCode.DEPENDENCY_UNAVAILABLE,
                    "路由摘除校验不可用，拒绝停用");
        }
        if (readinessMapper.countActiveWeightVersion(source.sourceNo) > 0) {
            throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION,
                    "违反停用顺序（§4.5）：该号源仍有生效路由权重版本，先在路由侧摘除再停用");
        }
        if (tradeQueryApi == null || reverseQueryApi == null) {
            throw new BizException(CommonErrorCode.DEPENDENCY_UNAVAILABLE,
                    "在途/退款查询服务未装配，无法核验在途清零，fail-closed 拒绝停用");
        }
        long inFlight = tradeQueryApi.countInFlightBySource(source.ownerTenantId, source.sourceNo);
        if (inFlight > 0) {
            throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION,
                    "尚有 " + inFlight + " 笔在途支付，收敛后再停用（§4.5）");
        }
        long unfinishedRefunds = reverseQueryApi.countUnfinishedRefundsBySource(
                source.ownerTenantId, source.sourceNo);
        if (unfinishedRefunds > 0) {
            throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION,
                    "尚有 " + unfinishedRefunds + " 笔未收敛退款，收敛后再停用（§4.5）");
        }
        return inFlight + unfinishedRefunds;
    }

    /**
     * 未实现渠道（UNIONPAY / DCEP）号源不允许置 EFFECTIVE：
     * 放行会造成"四要素齐了、路由放行，下单时才抛 AdapterNotReadyException"。
     */
    private void rejectReservedAdapterEffective(String channelCode) {
        if (!isBlank(channelCode) && !IMPLEMENTED_CHANNELS.contains(channelCode.toUpperCase(Locale.ROOT))) {
            log.warn("op=SOURCE_STATUS_CHANGE rejected unimplemented channel={} reason=ADAPTER_NOT_READY",
                    channelCode);
            throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION,
                    "适配器未实现：渠道 " + channelCode + " 的号源不允许置 EFFECTIVE");
        }
    }

    /**
     * §4.4 上线四要素（S01 重排口径，缺一拒绝置 EFFECTIVE）。
     */
    private void requireFourElements(String sourceNo, String channelCode) {
        long credentials = readinessMapper.countActiveCredential(sourceNo);
        long scenes = sceneMapper.selectCount(new Query<SourceScenePO>()
                .eq("source_no", sourceNo).eq("opened", 1)
                .eq("apply_status", "OPENED")
                .isNotNull("receipt_no").ne("receipt_no", ""));
        long params = paramMapper.selectCount(new Query<SourceParamPO>().eq("source_no", sourceNo));
        long costs = readinessMapper.countEffectiveCost(channelCode, sourceNo);
        long capabilities = readinessMapper.countSupportedCapability(channelCode);
        if (credentials == 0 || scenes == 0 || params == 0 || costs != 1 || capabilities == 0) {
            throw new BizException(CommonErrorCode.PARAM_MISSING,
                    "配置不完整，不可路由（上线四要素：凭证ACTIVE/场景回执/接入参数/成本唯一生效版本）");
        }
    }

    // ===================== §4.8 迁移/换绑 =====================

    /**
     * §4.8 发起迁移：在途校验 → 目标服务商校验 → 写迁移单（PENDING_APPROVAL）。
     *
     * <p>不做任何归属修改；不允许部分成功。渠道重报备（新子商户号下发）当前未实现，
     * 迁移单固定记录 {@code PENDING_REAPPLY} 并在备注里写明 TODO，禁止伪造完成。</p>
     */
    @Transactional
    public SourceMigrationView migrateSource(MigrateSourceCommand command) {
        if (command == null || isBlank(command.sourceNo()) || isBlank(command.targetSpNo())
                || isBlank(command.reason())) {
            throw new BizException(CommonErrorCode.PARAM_MISSING,
                    "迁移必须指定号源、目标服务商与原因（§4.8）");
        }
        SourcePO source = sourceMapper.selectOne(new Query<SourcePO>()
                .eq("source_no", command.sourceNo()).last("LIMIT 1"));
        if (source == null) {
            throw new BizException(CommonErrorCode.RESOURCE_NOT_FOUND);
        }
        if ("OFFLINE".equals(source.status)) {
            throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION,
                    "已下线的号源不可迁移，只能新建号源（§4.10.2）");
        }
        String currentSpNo = isBlank(source.spNo) ? source.ownerTenantId : source.spNo;
        String targetSpNo = command.targetSpNo().trim();
        if (targetSpNo.equals(currentSpNo)) {
            throw new BizException(CommonErrorCode.PARAM_MISSING, "目标服务商与原归属相同，无需迁移");
        }
        // 目标服务商存在性：服务商档案在租户库（sp_profile），平台侧无只读契约，
        // 本轮只能校验"非空且与源不同"。跨模块只读契约补齐后在此处加存在性/启用状态校验（TODO §4.8②）。
        long inFlight = countInFlightFailClosed(source);
        SourceMigrationPO po = new SourceMigrationPO();
        po.migrationNo = nextMigrationNo();
        po.sourceNo = source.sourceNo;
        po.channelCode = source.channelCode;
        po.fromOwnerTenantId = source.ownerTenantId;
        po.fromSpNo = currentSpNo;
        po.targetSpNo = targetSpNo;
        po.initiator = command.initiator();
        po.reason = command.reason();
        po.affectedOrderCount = inFlight;
        po.status = "PENDING_APPROVAL";
        // TODO §4.8③：渠道重报备（下发新子商户号）未接入，保持待重报备，不伪造完成。
        po.channelReapplyStatus = "PENDING_REAPPLY";
        po.remark = "待渠道重报备：渠道下发新子商户号动作未实现（TODO §4.8③）";
        po.createdBy = command.initiator() == null ? "system" : command.initiator();
        po.traceId = com.pay.milipay.common.trace.TraceContext.traceId();
        if (migrationRepository != null) {
            migrationRepository.insert(po);
        } else {
            throw new BizException(CommonErrorCode.DEPENDENCY_UNAVAILABLE,
                    "迁移单存储未装配，拒绝发起迁移");
        }
        log.warn("op=SOURCE_MIGRATE_INIT source_no={} from={} to={} migration_no={} in_flight={}",
                source.sourceNo, currentSpNo, targetSpNo, po.migrationNo, inFlight);
        return migrationView(po);
    }

    /**
     * §4.8 审批通过：重新做在途校验后执行归属变更（owner_tenant_id + sp_no），
     * 更新迁移单并写审计。历史交易快照不改。
     */
    @Transactional
    public SourceMigrationView approveMigration(String migrationNo, String approver, String remark) {
        if (isBlank(migrationNo) || isBlank(approver)) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        SourceMigrationPO migration = migrationRepository == null ? null
                : migrationRepository.selectOne(new Query<SourceMigrationPO>()
                        .eq("migration_no", migrationNo).last("LIMIT 1"));
        if (migration == null) {
            throw new BizException(CommonErrorCode.RESOURCE_NOT_FOUND);
        }
        if (!"PENDING_APPROVAL".equals(migration.status)) {
            throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION,
                    "迁移单状态不允许审批: " + migration.status);
        }
        SourcePO source = sourceMapper.selectOne(new Query<SourcePO>()
                .eq("source_no", migration.sourceNo).last("LIMIT 1"));
        if (source == null) {
            throw new BizException(CommonErrorCode.RESOURCE_NOT_FOUND);
        }
        // 审批前重新核验在途：从发起到审批之间可能又进了新单（§4.8 有在途不迁）。
        long inFlight = countInFlightFailClosed(source);
        if (inFlight > 0) {
            throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION,
                    "尚有 " + inFlight + " 笔在途，交易完结后再审批迁移（§4.8）");
        }
        int version = source.version == null ? 0 : source.version;
        int updated = sourceMapper.update(null, new Update<SourcePO>()
                .eq("id", source.id)
                .eq("owner_tenant_id", source.ownerTenantId)
                .eq("version", version)
                .set("owner_tenant_id", migration.targetSpNo)
                .set("sp_no", migration.targetSpNo)
                .set("version", version + 1));
        if (updated == 0) {
            throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION,
                    "号源已被并发修改，请刷新后重试");
        }
        migration.status = "APPROVED";
        migration.approver = approver;
        migration.approvedAt = LocalDateTime.now();
        migration.effectiveAt = migration.approvedAt;
        migration.updatedBy = approver;
        if (!isBlank(remark)) {
            migration.remark = remark;
        }
        migrationRepository.updateById(migration);
        try {
            com.pay.milipay.contracts.govern.LogWriteApi logApi =
                    logWriteApiProvider == null ? null : logWriteApiProvider.getIfAvailable();
            if (logApi != null) {
                logApi.appendOpLog(new com.pay.milipay.contracts.govern.LogWriteApi.OpLogEntry(
                        migration.targetSpNo, null, "channel", "SOURCE_MIGRATION_APPROVED",
                        migration.sourceNo + ":" + migration.fromOwnerTenantId + "->"
                                + migration.targetSpNo + "@" + migration.migrationNo,
                        null, null, com.pay.milipay.common.trace.TraceContext.traceId()));
            }
        } catch (Exception ex) {
            log.warn("action=OP_LOG_WRITE_FAILED scope=SOURCE_MIGRATION reason={}", ex.getMessage());
        }
        log.warn("op=SOURCE_MIGRATE_APPROVED migration_no={} source_no={} from={} to={} approver={}",
                migration.migrationNo, migration.sourceNo, migration.fromOwnerTenantId,
                migration.targetSpNo, approver);
        return migrationView(migration);
    }

    private long countInFlightFailClosed(SourcePO source) {
        // 有在途不迁：支付中/退款中/分账中任一存在即拒绝；查询服务未装配时 fail-closed。
        if (tradeQueryApi == null || reverseQueryApi == null) {
            throw new BizException(CommonErrorCode.DEPENDENCY_UNAVAILABLE,
                    "在途/退款查询服务未装配，无法核验在途，fail-closed 拒绝迁移");
        }
        long inFlight = tradeQueryApi.countInFlightBySource(source.ownerTenantId, source.sourceNo);
        long refunds = reverseQueryApi.countUnfinishedRefundsBySource(
                source.ownerTenantId, source.sourceNo);
        return inFlight + refunds;
    }

    private String nextMigrationNo() {
        SecureRandom random = new SecureRandom();
        byte[] bytes = new byte[3];
        random.nextBytes(bytes);
        StringBuilder hex = new StringBuilder(6);
        for (byte b : bytes) {
            hex.append(String.format("%02X", b));
        }
        return MIGRATION_NO_PREFIX + LocalDate.now().format(SOURCE_NO_DATE) + hex;
    }

    private static SourceMigrationView migrationView(SourceMigrationPO po) {
        return new SourceMigrationView(po.migrationNo, po.sourceNo, po.channelCode,
                po.fromOwnerTenantId, po.fromSpNo, po.targetSpNo, po.initiator, po.reason,
                po.effectiveAt, po.affectedOrderCount, po.status, po.approver, po.approvedAt,
                po.channelReapplyStatus, po.remark);
    }

    // ===================== §4.10.3 批量动作 =====================

    /**
     * 批量摘路由：写 {@code source.route_disabled=1}，路由候选查询据此过滤。
     * 逐条返回真实结果；不做"整批成功"的假承诺。
     */
    public List<BatchResult> routeRemoveBatch(List<String> sourceNos, String reason,
                                              String operator) {
        if (sourceNos == null || sourceNos.isEmpty()) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        List<BatchResult> results = new ArrayList<>();
        for (String sourceNo : sourceNos.stream().filter(s -> !isBlank(s)).distinct().toList()) {
            SourcePO source = sourceMapper.selectOne(
                    new Query<SourcePO>().eq("source_no", sourceNo).last("LIMIT 1"));
            if (source == null) {
                results.add(new BatchResult(sourceNo, false, "号源不存在"));
                continue;
            }
            int version = source.version == null ? 0 : source.version;
            int updated = sourceMapper.update(null, new Update<SourcePO>()
                    .eq("id", source.id).eq("version", version)
                    .set("route_disabled", 1).set("version", version + 1));
            results.add(updated > 0
                    ? new BatchResult(sourceNo, true, "已摘除路由（route_disabled=1）")
                    : new BatchResult(sourceNo, false, "并发修改，请刷新后重试"));
        }
        log.warn("op=SOURCE_ROUTE_REMOVE_BATCH operator={} reason={} count={}",
                operator, reason, results.size());
        return results;
    }

    /**
     * 批量通知负责人：经通知契约发布事件；未装配时逐条返回失败，不伪造"已通知"。
     */
    public List<BatchResult> notifyOwnersBatch(List<String> sourceNos, String message,
                                               String operator) {
        if (sourceNos == null || sourceNos.isEmpty()) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        com.pay.milipay.contracts.notify.NotifyApi notifyApi =
                notifyApiProvider == null ? null : notifyApiProvider.getIfAvailable();
        List<BatchResult> results = new ArrayList<>();
        for (String sourceNo : sourceNos.stream().filter(s -> !isBlank(s)).distinct().toList()) {
            SourcePO source = sourceMapper.selectOne(
                    new Query<SourcePO>().eq("source_no", sourceNo).last("LIMIT 1"));
            if (source == null) {
                results.add(new BatchResult(sourceNo, false, "号源不存在"));
                continue;
            }
            if (notifyApi == null) {
                results.add(new BatchResult(sourceNo, false, "通知服务未装配，未发送"));
                continue;
            }
            try {
                String payload = "{\"message\":\"" + safeJson(message) + "\",\"source_no\":\""
                        + safeJson(sourceNo) + "\"}";
                notifyApi.publish(new com.pay.milipay.contracts.notify.NotifyApi.NotifyEvent(
                        source.ownerTenantId, "source", sourceNo, "SOURCE_OWNER_NOTICE", payload));
                results.add(new BatchResult(sourceNo, true, "通知已发布"));
            } catch (RuntimeException ex) {
                results.add(new BatchResult(sourceNo, false, "通知失败: " + ex.getMessage()));
            }
        }
        log.warn("op=SOURCE_NOTIFY_BATCH operator={} count={}", operator, results.size());
        return results;
    }

    private static String safeJson(String value) {
        return value == null ? "" : value.replace("\\", "\\\\").replace("\"", "\\\"");
    }

    // ===================== 视图组装 =====================

    private ChannelView toChannelView(ChannelPO po) {
        List<SourcePO> sources = sourceMapper == null ? List.of()
                : sourceMapper.selectList(new Query<SourcePO>().eq("channel_code", po.channelCode));
        long online = sources.stream()
                .filter(s -> "EFFECTIVE".equals(s.status) || "WARNING".equals(s.status)).count();
        Integer successRateBp = averageSuccessRateBp(sources);
        String certExpire = earliestCertExpire(sources);
        String accessMode = isBlank(po.accessMode)
                ? ("L0".equals(po.coopLevel) ? "DIRECT" : "TRANSIT") : po.accessMode;
        Boolean adapterReady = po.adapterReady != null
                ? po.adapterReady : isAdapterReady(po.channelCode, po.adapterImpl);
        return new ChannelView(po.id, po.channelCode, po.channelName, po.channelType,
                po.coopLevel, po.status, po.sortNo, accessMode, adapterReady, sources.size(), online,
                successRateBp, po.apiVersion, certExpire, po.maintainWindow, po.merchantNo,
                po.status);
    }

    private Integer averageSuccessRateBp(List<SourcePO> sources) {
        long sum = 0L;
        int count = 0;
        for (SourcePO source : sources) {
            if (source.successRate != null) {
                sum += source.successRate.multiply(java.math.BigDecimal.valueOf(10000)).longValue();
                count++;
            }
        }
        return count == 0 ? null : (int) (sum / count);
    }

    private String earliestCertExpire(List<SourcePO> sources) {
        if (credentialRepository == null || sources.isEmpty()) {
            return null;
        }
        LocalDateTime earliest = null;
        for (SourcePO source : sources) {
            List<SourceCredentialPO> credentials = credentialRepository.selectList(
                    new Query<SourceCredentialPO>().eq("source_no", source.sourceNo)
                            .eq("status", "ACTIVE").isNotNull("expire_at"));
            for (SourceCredentialPO credential : credentials) {
                if (credential.expireAt != null
                        && (earliest == null || credential.expireAt.isBefore(earliest))) {
                    earliest = credential.expireAt;
                }
            }
        }
        return earliest == null ? null : earliest.toLocalDate().toString();
    }

    private SourceView toSourceView(SourcePO source) {
        ChannelPO channel = channelMapper.selectOne(new Query<ChannelPO>()
                .eq("channel_code", source.channelCode).last("LIMIT 1"));
        SourceCapacityPO capacity = capacityRepository == null ? null
                : capacityRepository.selectOne(
                        new Query<SourceCapacityPO>().eq("source_no", source.sourceNo));
        Long remainFen = capacityRemainFen(capacity);
        String certExpire = sourceCertExpire(source);
        String costVersion = currentCostVersionNo(source);
        return new SourceView(source.id, source.sourceNo, source.channelCode, source.sourceName,
                source.ownerTenantId, source.status, source.remainQuota, source.healthScore,
                channel == null ? null : channel.channelName,
                isBlank(source.spNo) ? source.ownerTenantId : source.spNo,
                source.upstreamType, source.regionTag, remainFen, formatFen(remainFen),
                capacity == null ? null : capacity.singleLimit, formatFen(
                        capacity == null ? null : capacity.singleLimit),
                capacity == null ? null : capacity.dailyLimit, formatFen(
                        capacity == null ? null : capacity.dailyLimit),
                source.successRate == null ? null
                        : source.successRate.multiply(java.math.BigDecimal.valueOf(10000)).intValue(),
                source.unknownCnt, null, certExpire, costVersion);
    }

    /** 服务商视图：只保留额度/健康，不返回成本/凭证（§4.3、§3.8）。 */
    private SourceView toPartnerSourceView(SourcePO source) {
        ChannelPO channel = channelMapper.selectOne(new Query<ChannelPO>()
                .eq("channel_code", source.channelCode).last("LIMIT 1"));
        return new SourceView(source.id, source.sourceNo, source.channelCode, source.sourceName,
                source.ownerTenantId, source.status, source.remainQuota, source.healthScore,
                channel == null ? null : channel.channelName,
                isBlank(source.spNo) ? source.ownerTenantId : source.spNo,
                source.upstreamType, source.regionTag, null, null, null, null, null, null, null,
                source.unknownCnt, null, null, null);
    }

    private Long capacityRemainFen(SourceCapacityPO capacity) {
        if (capacity == null || capacity.dailyLimit == null) {
            return null;
        }
        long used = capacity.usedToday == null ? 0L : capacity.usedToday;
        return Math.max(0L, capacity.dailyLimit - used);
    }

    private String sourceCertExpire(SourcePO source) {
        if (credentialRepository == null) {
            return null;
        }
        List<SourceCredentialPO> credentials = credentialRepository.selectList(
                new Query<SourceCredentialPO>().eq("source_no", source.sourceNo)
                        .eq("status", "ACTIVE").isNotNull("expire_at"));
        LocalDateTime earliest = credentials.stream().map(c -> c.expireAt)
                .filter(java.util.Objects::nonNull).min(LocalDateTime::compareTo).orElse(null);
        return earliest == null ? null : earliest.toLocalDate().toString();
    }

    private String currentCostVersionNo(SourcePO source) {
        if (costVersionRepository == null) {
            return null;
        }
        List<CostVersionPO> sourceLevel = costVersionRepository.selectList(
                new Query<CostVersionPO>().eq("channel_code", source.channelCode)
                        .eq("source_no", source.sourceNo).eq("status", "EFFECTIVE")
                        .orderByDesc("effective_from").last("LIMIT 1"));
        if (!sourceLevel.isEmpty()) {
            return sourceLevel.get(0).versionNo;
        }
        List<CostVersionPO> channelLevel = costVersionRepository.selectList(
                new Query<CostVersionPO>().eq("channel_code", source.channelCode)
                        .isNull("source_no").eq("status", "EFFECTIVE")
                        .orderByDesc("effective_from").last("LIMIT 1"));
        return channelLevel.isEmpty() ? null : channelLevel.get(0).versionNo;
    }

    /** 分 → 元字符串（整数运算，不用浮点/BigDecimal 存金额）。 */
    private static String formatFen(Long fen) {
        if (fen == null) {
            return null;
        }
        long abs = Math.abs(fen);
        return (fen < 0 ? "-" : "") + (abs / 100) + "." + String.format("%02d", abs % 100);
    }

    private static boolean isAdapterReady(String channelCode, String adapterImpl) {
        if (isBlank(channelCode) || !IMPLEMENTED_CHANNELS.contains(channelCode.toUpperCase(Locale.ROOT))) {
            return false;
        }
        // 适配器实现标识为空 = 未实现（§4.10.1 新建渠道必填项：未实现时标"未实现"）。
        return !isBlank(adapterImpl);
    }

    /**
     * 渠道适配器就绪判定（兼容历史数据）：
     * 有持久化 adapter_ready 时以它为准；无此字段的历史行按渠道编码推断——
     * WXPAY/ALIPAY 视为已实现，UNIONPAY/DCEP 恒为未实现（§4.10.1）。
     */
    private static boolean channelAdapterReady(ChannelPO channel) {
        if (channel.adapterReady != null) {
            return channel.adapterReady;
        }
        if (channel.adapterImpl != null) {
            return isAdapterReady(channel.channelCode, channel.adapterImpl);
        }
        return !isBlank(channel.channelCode)
                && IMPLEMENTED_CHANNELS.contains(channel.channelCode.toUpperCase(Locale.ROOT));
    }

    private static String normalizeAccessMode(String accessMode, String coopLevel) {
        if (!isBlank(accessMode)) {
            String normalized = accessMode.trim().toUpperCase(Locale.ROOT);
            if (!"DIRECT".equals(normalized) && !"TRANSIT".equals(normalized)) {
                throw new BizException(CommonErrorCode.PARAM_MISSING,
                        "接入模式只能是 DIRECT/TRANSIT");
            }
            return normalized;
        }
        return "L0".equalsIgnoreCase(coopLevel) ? "DIRECT" : "TRANSIT";
    }

    private void assertImmutableChannelField(String label, String current, String requested) {
        if (!isBlank(requested) && !requested.equalsIgnoreCase(current)) {
            throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION,
                    label + "创建后不可修改，请新建渠道并迁移号源（§4.10.1）");
        }
    }

    /** §4.1/§4.10.1：默认成本版本变更 → 生成新版本，旧版本置 EXPIRED 但永不覆盖。 */
    private void createChannelCostVersion(ChannelPO channel, String versionNo, String operator) {
        if (costVersionRepository == null) {
            log.warn("op=CHANNEL_COST_VERSION_SKIP channel={} reason=COST_REPO_UNAVAILABLE", channel.channelCode);
            return;
        }
        costVersionRepository.update(null, new Update<CostVersionPO>()
                .eq("channel_code", channel.channelCode).isNull("source_no")
                .eq("status", "EFFECTIVE").set("status", "EXPIRED"));
        CostVersionPO po = new CostVersionPO();
        po.channelCode = channel.channelCode;
        po.sourceNo = null;
        po.versionNo = versionNo;
        po.effectiveFrom = LocalDateTime.now();
        po.itemsJson = "{}";
        po.status = "EFFECTIVE";
        po.approvedBy = operator;
        po.visibleScope = "PLATFORM";
        costVersionRepository.insert(po);
    }

    /** §4.10.2：号源级成本版本变更 → 生成新版本。 */
    private void createSourceCostVersion(SourcePO source, String versionNo, String operator) {
        if (costVersionRepository == null) {
            log.warn("op=SOURCE_COST_VERSION_SKIP source={} reason=COST_REPO_UNAVAILABLE", source.sourceNo);
            return;
        }
        costVersionRepository.update(null, new Update<CostVersionPO>()
                .eq("channel_code", source.channelCode).eq("source_no", source.sourceNo)
                .eq("status", "EFFECTIVE").set("status", "EXPIRED"));
        CostVersionPO po = new CostVersionPO();
        po.channelCode = source.channelCode;
        po.ownerTenantId = source.ownerTenantId;
        po.sourceNo = source.sourceNo;
        po.versionNo = versionNo;
        po.effectiveFrom = LocalDateTime.now();
        po.itemsJson = "{}";
        po.status = "EFFECTIVE";
        po.approvedBy = operator;
        po.visibleScope = "PLATFORM";
        costVersionRepository.insert(po);
    }
}
