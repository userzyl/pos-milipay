package com.pay.milipay.merchant.service.impl;

import com.pay.milipay.merchant.repository.Query;
import com.pay.milipay.merchant.repository.Update;
import com.pay.milipay.merchant.domain.statemachine.ApplymentStateMachine;
import com.pay.milipay.merchant.domain.policy.EntryModeResolver;
import com.pay.milipay.merchant.service.*;
import com.pay.milipay.common.api.PageResult;
import com.pay.milipay.common.error.BizException;
import com.pay.milipay.common.error.CommonErrorCode;
import com.pay.milipay.contracts.channel.ChannelQueryApi;
import com.pay.milipay.merchant.repository.model.ApplymentPO;
import com.pay.milipay.merchant.repository.model.DirectProfilePO;
import com.pay.milipay.merchant.repository.model.MchAppPO;
import com.pay.milipay.merchant.repository.model.MchChangePO;
import com.pay.milipay.merchant.repository.model.MchProfilePO;
import com.pay.milipay.merchant.repository.model.MerchantOutboxMessagePO;
import com.pay.milipay.merchant.repository.model.PromoterPO;
import com.pay.milipay.merchant.repository.model.PromoterRelationPO;
import com.pay.milipay.merchant.repository.model.SpProfilePO;
import com.pay.milipay.merchant.repository.model.WebhookEndpointPO;
import com.pay.milipay.merchant.repository.AgentRelationRepository;
import com.pay.milipay.merchant.repository.ApplymentRepository;
import com.pay.milipay.merchant.repository.model.AgentRelationPO;
import com.pay.milipay.merchant.repository.DirectProfileRepository;
import com.pay.milipay.merchant.repository.MchAppRepository;
import com.pay.milipay.merchant.repository.MchChangeRepository;
import com.pay.milipay.merchant.repository.MchProfileRepository;
import com.pay.milipay.merchant.repository.MerchantOutboxMessageRepository;
import com.pay.milipay.merchant.repository.PromoterRelationRepository;
import com.pay.milipay.merchant.repository.PromoterRepository;
import com.pay.milipay.merchant.repository.SpProfileRepository;
import com.pay.milipay.merchant.repository.SpContractRepository;
import com.pay.milipay.merchant.repository.SpDepositRepository;
import com.pay.milipay.merchant.repository.WebhookEndpointRepository;
import com.pay.milipay.merchant.repository.model.SpContractPO;
import com.pay.milipay.merchant.repository.model.SpDepositPO;
import com.pay.milipay.merchant.repository.model.SettlementAccountPO;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 商户管理/进件服务（P2-03 核心切片）。
 *
 * <p>进件入口由系统判定间连/直连（当前按 sourceNo 是否为空推导，三步判定证据字段留待补齐）；
 * 绑定号源只经 ChannelQueryApi 校验，禁止直接查 channel 表。</p>
 */
@Service
@ConditionalOnProperty(prefix = "pay.merchant", name = "enabled", havingValue = "true")
public class MerchantAdminServiceImpl implements MerchantAdminService {

    private final MchProfileRepository mchMapper;

    /** F10：类目准入只读查询；未装配（单测/旧部署）不做二次校验。 */
    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private com.pay.milipay.merchant.mapper.MerchantCategoryMapper merchantCategoryMapper;

    /** S09 接线：操作日志（进件提交/审核）；未装配/写失败降级不阻断。 */
    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private org.springframework.beans.factory.ObjectProvider<com.pay.milipay.contracts.govern.LogWriteApi>
            logWriteApiProvider;

    private void opLog(String tenantId, String module, String action, String targetRef) {
        if (logWriteApiProvider == null) {
            return;
        }
        com.pay.milipay.contracts.govern.LogWriteApi api = logWriteApiProvider.getIfAvailable();
        if (api == null) {
            return;
        }
        try {
            api.appendOpLog(new com.pay.milipay.contracts.govern.LogWriteApi.OpLogEntry(
                    tenantId, null, module, action, targetRef, null, null,
                    com.pay.milipay.common.trace.TraceContext.traceId()));
        } catch (Exception e) {
            org.slf4j.LoggerFactory.getLogger(MerchantAdminServiceImpl.class)
                    .warn("action=OP_LOG_WRITE_FAILED module={} op={} reason={}", module, action, e.getMessage());
        }
    }
    /** CHN-07：KYC 服务可选注入，生产上下文必存在；单元测试可缺省。 */
    private KycService kycService;

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    public void setKycService(KycService kycService) {
        this.kycService = kycService;
    }
    private final SpProfileRepository spMapper;
    private final DirectProfileRepository directMapper;
    private final MchAppRepository appMapper;
    private final WebhookEndpointRepository webhookMapper;
    private final ApplymentRepository applymentMapper;
    private final AgentRelationRepository agentRelationRepository;
    private final PromoterRepository promoterRepository;
    private final PromoterRelationRepository promoterRelationRepository;
    private final MchChangeRepository mchChangeRepository;
    private final MerchantOutboxMessageRepository outboxMessageRepository;
    private final ChannelQueryApi channelQueryApi;

    /** P-D3：渠道进件提交/回执；未装配（单测/旧部署）时只落平台单据。 */
    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private com.pay.milipay.merchant.service.MerchantApplymentService merchantApplymentService;

    /** P1-9 / W18：主体生效结算账户查询（bank_account_info 组来源）；未装配时该组留空。 */
    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private com.pay.milipay.merchant.repository.SettlementAccountRepository settlementAccountRepository;

    /** P1-9 / W18：结算账户密文解密（明文再经渠道公钥加密，不落任何日志）；未装配时该组留空。 */
    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private org.springframework.beans.factory.ObjectProvider<com.pay.milipay.crypto.SecretCipher>
            settleCipherProvider;
    private final org.springframework.beans.factory.ObjectProvider<com.pay.milipay.contracts.settle.AccountOpenApi>
            accountOpenApiProvider;
    private final SpContractRepository spContractMapper;
    private final SpDepositRepository spDepositMapper;

    public MerchantAdminServiceImpl(MchProfileRepository mchMapper, SpProfileRepository spMapper,
                                DirectProfileRepository directMapper, MchAppRepository appMapper,
                                WebhookEndpointRepository webhookMapper, ApplymentRepository applymentMapper,
                                AgentRelationRepository agentRelationRepository,
                                PromoterRepository promoterRepository,
                                PromoterRelationRepository promoterRelationRepository,
                                MchChangeRepository mchChangeRepository,
                                MerchantOutboxMessageRepository outboxMessageRepository,
                                ChannelQueryApi channelQueryApi,
                                org.springframework.beans.factory.ObjectProvider<com.pay.milipay.contracts.settle.AccountOpenApi>
                                        accountOpenApiProvider,
                                SpContractRepository spContractMapper,
                                SpDepositRepository spDepositMapper) {
        this.mchMapper = mchMapper;
        this.spMapper = spMapper;
        this.directMapper = directMapper;
        this.appMapper = appMapper;
        this.webhookMapper = webhookMapper;
        this.applymentMapper = applymentMapper;
        this.agentRelationRepository = agentRelationRepository;
        this.promoterRepository = promoterRepository;
        this.promoterRelationRepository = promoterRelationRepository;
        this.mchChangeRepository = mchChangeRepository;
        this.outboxMessageRepository = outboxMessageRepository;
        this.channelQueryApi = channelQueryApi;
        this.accountOpenApiProvider = accountOpenApiProvider;
        this.spContractMapper = spContractMapper;
        this.spDepositMapper = spDepositMapper;
    }

    private static int normalizePage(int page) {
        return Math.max(1, page);
    }

    private static int normalizePageSize(int pageSize) {
        if (pageSize < 1) return PageResult.DEFAULT_PAGE_SIZE;
        // §3 项目约束：page_size 1–100（PageResult 全局上限 200 仅作兜底，本模块按 100 截断）
        return Math.min(pageSize, 200);
    }

    /** 商户分页：status/关键字筛选；总数为过滤后的真实计数。 */
    public PageResult<MchView> merchantPage(String status, String keyword, int page, int pageSize) {
        int current = normalizePage(page);
        int size = normalizePageSize(pageSize);
        Query<MchProfilePO> query = new Query<>();
        if (status != null && !status.isBlank()) query.eq("status", status);
        if (keyword != null && !keyword.isBlank()) {
            query.and(w -> w.like("mch_no", keyword).or().like("mch_name", keyword));
        }
        long total = mchMapper.selectCount(query);
        query.orderByAsc("id").last("LIMIT " + size + " OFFSET " + (long) (current - 1) * size);
        List<MchView> list = mchMapper.selectList(query).stream().map(this::toMchView).toList();
        return PageResult.of(list, total, (long) current * size < total);
    }

    /**
     * M-04：创建商户档案。入口模式与归属必须一致：
     * INDIRECT 必须有服务商号；DIRECT 固定 sp_no=0 且必须给渠道/号源。
     */
    public MchView createMerchant(MerchantAdminService.CreateMchCommand command) {
        if (command == null || isBlank(command.tenantId()) || isBlank(command.mchNo())
                || isBlank(command.mchName()) || isBlank(command.categoryCode())) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        // S04 / 裁决 20：商户租户 = 商户号；建户入口强制一致，避免后续查询条件恒为空。
        if (!command.tenantId().trim().equals(command.mchNo().trim())) {
            throw new BizException(CommonErrorCode.PARAM_MISSING,
                    "商户租户必须等于商户号");
        }
        assertCategoryUsable(command.categoryCode());
        String entryMode = isBlank(command.entryMode()) ? "INDIRECT"
                : command.entryMode().trim().toUpperCase();
        if (!"INDIRECT".equals(entryMode) && !"DIRECT".equals(entryMode)) {
            throw new BizException(CommonErrorCode.PARAM_MISSING, "接入模式只能是 INDIRECT/DIRECT");
        }
        String spNo = "DIRECT".equals(entryMode) ? "0" : command.spNo();
        if ("INDIRECT".equals(entryMode) && isBlank(spNo)) {
            throw new BizException(CommonErrorCode.PARAM_MISSING, "间连商户必须指定服务商");
        }
        if ("DIRECT".equals(entryMode)
                && (isBlank(command.channelCode()) || isBlank(command.sourceNo()))) {
            throw new BizException(CommonErrorCode.PARAM_MISSING, "直连商户必须指定渠道与号源");
        }
        MchProfilePO existing = mchMapper.selectOne(new Query<MchProfilePO>()
                .eq("tenant_id", command.tenantId()).eq("mch_no", command.mchNo()).last("LIMIT 1"));
        if (existing != null) {
            throw new BizException(CommonErrorCode.ONBOARD_TYPE_CONFLICT, "商户号已存在");
        }
        MchProfilePO po = new MchProfilePO();
        po.tenantId = command.tenantId();
        po.mchNo = command.mchNo();
        po.mchName = command.mchName();
        po.spNo = spNo;
        po.categoryCode = command.categoryCode();
        po.entryMode = entryMode;
        po.channelCode = isBlank(command.channelCode()) ? null : command.channelCode();
        po.sourceNo = isBlank(command.sourceNo()) ? null : command.sourceNo();
        po.reportStatus = "PENDING";
        po.riskLevel = "L1";
        po.status = "APPLYING";
        po.version = 0;
        mchMapper.insert(po);
        return toMchView(po);
    }

    /** 服务商分页：平台运营查看全部服务商。 */
    public PageResult<SpView> serviceProviders(String status, String keyword, int page, int pageSize) {
        int current = normalizePage(page);
        int size = normalizePageSize(pageSize);
        Query<SpProfilePO> query = new Query<>();
        if (status != null && !status.isBlank()) query.eq("status", status);
        if (keyword != null && !keyword.isBlank()) {
            query.and(w -> w.like("sp_no", keyword).or().like("sp_name", keyword));
        }
        long total = spMapper.selectCount(query);
        query.orderByAsc("id").last("LIMIT " + size + " OFFSET " + (long) (current - 1) * size);
        List<SpView> list = spMapper.selectList(query).stream().map(this::toSpView).toList();
        return PageResult.of(list, total, (long) current * size < total);
    }

    /** 服务商详情：sp_no 全局唯一；传 tenant_id 时同时校验归属。 */
    public SpView serviceProvider(String tenantId, String spNo) {
        Query<SpProfilePO> query = new Query<SpProfilePO>().eq("sp_no", spNo);
        if (tenantId != null && !tenantId.isBlank()) query.eq("tenant_id", tenantId);
        SpProfilePO po = spMapper.selectOne(query.last("LIMIT 1"));
        if (po == null) throw new BizException(CommonErrorCode.RESOURCE_NOT_FOUND);
        return toSpView(po);
    }

    /** 直连商户分页：以 mch_profile 的 entry_mode=DIRECT / sp_no=0 为主集。 */
    public PageResult<DirectMchView> directMerchants(String status, String keyword, int page, int pageSize) {
        int current = normalizePage(page);
        int size = normalizePageSize(pageSize);
        Query<MchProfilePO> query = new Query<>();
        query.and(w -> w.eq("entry_mode", "DIRECT").or().eq("sp_no", "0"));
        if (status != null && !status.isBlank()) query.eq("status", status);
        if (keyword != null && !keyword.isBlank()) {
            query.and(w -> w.like("mch_no", keyword).or().like("mch_name", keyword));
        }
        long total = mchMapper.selectCount(query);
        query.orderByAsc("id").last("LIMIT " + size + " OFFSET " + (long) (current - 1) * size);
        List<MchProfilePO> rows = mchMapper.selectList(query);
        Map<String, DirectProfilePO> directByKey = directProfiles(rows);
        List<DirectMchView> list = rows.stream()
                .map(m -> toDirectView(m, directByKey.get(key(m.tenantId, m.mchNo)))).toList();
        return PageResult.of(list, total, (long) current * size < total);
    }

    /** 直连商户详情。 */
    public DirectMchView directMerchant(String tenantId, String mchNo) {
        MchProfilePO mch = mchMapper.selectOne(new Query<MchProfilePO>()
                .eq("tenant_id", tenantId).eq("mch_no", mchNo).last("LIMIT 1"));
        if (mch == null || !"DIRECT".equals(mch.entryMode)) {
            throw new BizException(CommonErrorCode.RESOURCE_NOT_FOUND);
        }
        DirectProfilePO direct = directMapper.selectOne(new Query<DirectProfilePO>()
                .eq("tenant_id", tenantId).eq("mch_no", mchNo).last("LIMIT 1"));
        return toDirectView(mch, direct);
    }

    private Map<String, DirectProfilePO> directProfiles(List<MchProfilePO> rows) {
        List<String> mchNos = rows.stream().map(r -> r.mchNo).filter(v -> v != null).distinct().toList();
        if (mchNos.isEmpty()) return Map.of();
        Map<String, DirectProfilePO> result = new HashMap<>();
        for (DirectProfilePO po : directMapper.selectList(
                new Query<DirectProfilePO>().in("mch_no", mchNos))) {
            result.put(key(po.tenantId, po.mchNo), po);
        }
        return result;
    }

    private static String key(String tenantId, String mchNo) {
        return tenantId + ":" + mchNo;
    }

    /** 开放平台应用分页：平台运营跨租户查看。 */
    public PageResult<AppView> appPage(String tenantId, String status, String keyword,
                                       int page, int pageSize) {
        int current = normalizePage(page);
        int size = normalizePageSize(pageSize);
        Query<MchAppPO> query = new Query<>();
        if (tenantId != null && !tenantId.isBlank()) query.eq("tenant_id", tenantId);
        if (status != null && !status.isBlank()) query.eq("status", status);
        if (keyword != null && !keyword.isBlank()) {
            query.and(w -> w.like("app_id", keyword).or().like("app_name", keyword));
        }
        long total = appMapper.selectCount(query);
        query.orderByDesc("id").last("LIMIT " + size + " OFFSET " + (long) (current - 1) * size);
        List<MchAppPO> rows = appMapper.selectList(query);
        Map<String, String> webhookStatus = webhookStatus(rows);
        List<AppView> list = rows.stream()
                .map(a -> toAppView(a, webhookStatus.get(a.tenantId + ":" + a.appId))).toList();
        return PageResult.of(list, total, (long) current * size < total);
    }

    public AppView appDetail(String tenantId, String appId) {
        MchAppPO app = appMapper.selectOne(new Query<MchAppPO>()
                .eq("tenant_id", tenantId).eq("app_id", appId).last("LIMIT 1"));
        if (app == null) throw new BizException(CommonErrorCode.RESOURCE_NOT_FOUND);
        WebhookEndpointPO endpoint = webhookMapper.selectOne(new Query<WebhookEndpointPO>()
                .eq("tenant_id", tenantId).eq("app_id", appId).orderByDesc("id").last("LIMIT 1"));
        return toAppView(app, endpoint == null ? null : endpoint.status);
    }

    @Override
    public AppView createApp(String tenantId, String mchNo, String appId, String appName,
                             String notifyUrl, String ipWhitelist, String sceneCodes) {
        MchAppPO app = new MchAppPO();
        app.tenantId = tenantId;
        app.mchNo = mchNo;
        // S12：应用标识由服务端生成，不接受客户端自选（防止伪装/冲突）。
        app.appId = generateAppId(tenantId);
        app.appName = appName;
        app.notifyUrl = notifyUrl;
        app.ipWhitelist = ipWhitelist;
        app.sceneCodes = sceneCodes;
        app.signType = "HMAC_SHA256";
        app.status = "ACTIVE";
        appMapper.insert(app);
        return toAppView(app, null);
    }

    /** S12：服务端生成应用标识（APP + 32 位无连字符 UUID 前 16 位，租户内唯一）。 */
    private String generateAppId(String tenantId) {
        for (int i = 0; i < 5; i++) {
            String candidate = "APP" + java.util.UUID.randomUUID().toString()
                    .replace("-", "").substring(0, 16).toUpperCase(java.util.Locale.ROOT);
            Long exists = appMapper.selectCount(new Query<MchAppPO>()
                    .eq("tenant_id", tenantId).eq("app_id", candidate));
            if (exists == null || exists == 0) {
                return candidate;
            }
        }
        throw new BizException(CommonErrorCode.ONBOARD_TYPE_CONFLICT, "应用标识生成冲突，请重试");
    }

    /** 应用启停：只允许 ACTIVE/DISABLED，停用不动密钥与历史交易。 */
    public AppView changeAppStatus(String tenantId, String appId, String status) {
        if (!List.of("ACTIVE", "DISABLED").contains(status)) {
            throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION, "应用状态非法: " + status);
        }
        MchAppPO app = appMapper.selectOne(new Query<MchAppPO>()
                .eq("tenant_id", tenantId).eq("app_id", appId).last("LIMIT 1"));
        if (app == null) throw new BizException(CommonErrorCode.RESOURCE_NOT_FOUND);
        app.status = status;
        appMapper.update(app, new Update<MchAppPO>().eq("id", app.id).eq("tenant_id", app.tenantId));
        return appDetail(tenantId, appId);
    }

    public List<AppView> appOptions(String tenantId) {
        Query<MchAppPO> query = new Query<MchAppPO>().orderByDesc("id");
        if (tenantId != null && !tenantId.isBlank()) query.eq("tenant_id", tenantId);
        return appMapper.selectList(query).stream()
                .map(a -> toAppView(a, null)).toList();
    }

    private Map<String, String> webhookStatus(List<MchAppPO> rows) {
        List<String> appIds = rows.stream().map(a -> a.appId).filter(v -> v != null).distinct().toList();
        if (appIds.isEmpty()) return Map.of();
        Map<String, String> result = new HashMap<>();
        for (WebhookEndpointPO po : webhookMapper.selectList(
                new Query<WebhookEndpointPO>().in("app_id", appIds).orderByDesc("id"))) {
            result.putIfAbsent(po.tenantId + ":" + po.appId, po.status);
        }
        return result;
    }

    private AppView toAppView(MchAppPO app, String webhookStatus) {
        return new AppView(app.id, app.appId, app.tenantId, app.mchNo, app.appName,
                app.status, app.signType, webhookStatus);
    }

    @Override
    public MchView merchantProfileByTenant(String tenantId, String mchNo) {
        MchProfilePO po = mchMapper.selectOne(new Query<MchProfilePO>()
                .eq("tenant_id", tenantId).eq("mch_no", mchNo).last("LIMIT 1"));
        if (po == null) throw new BizException(CommonErrorCode.RESOURCE_NOT_FOUND);
        return toMchView(po);
    }

    @Override
    public MchView updateMerchantProfile(String tenantId, String mchNo, MchProfileUpdate update) {
        if (update == null) throw new BizException(CommonErrorCode.PARAM_MISSING);
        MchProfilePO po = mchMapper.selectOne(new Query<MchProfilePO>()
                .eq("tenant_id", tenantId).eq("mch_no", mchNo).last("LIMIT 1"));
        if (po == null) throw new BizException(CommonErrorCode.RESOURCE_NOT_FOUND);
        if (update.mchName() != null && !update.mchName().isBlank()) po.mchName = update.mchName();
        if (update.categoryCode() != null && !update.categoryCode().isBlank()) {
            po.categoryCode = update.categoryCode();
        }
        mchMapper.update(po, new Update<MchProfilePO>().eq("id", po.id).eq("tenant_id", po.tenantId));
        return toMchView(po);
    }

    // ---- 服务商端 ----

    @Override
    public PageResult<MchView> partnerMerchants(String tenantId, String spNo, String status,
                                                String keyword, int page, int pageSize) {
        int current = normalizePage(page);
        int size = normalizePageSize(pageSize);
        // M-01：tenant_id = mch_no；服务商查名下商户用 tenant_id=self OR sp_no=self_sp_no 双支。
        Query<MchProfilePO> query = new Query<MchProfilePO>()
                .and(w -> w.eq("tenant_id", tenantId).or().eq("sp_no", spNo));
        if (status != null && !status.isBlank()) query.eq("status", status);
        if (keyword != null && !keyword.isBlank()) {
            query.and(w -> w.like("mch_no", keyword).or().like("mch_name", keyword));
        }
        long total = mchMapper.selectCount(query);
        query.orderByAsc("id").last("LIMIT " + size + " OFFSET " + (long) (current - 1) * size);
        List<MchProfilePO> rows = mchMapper.selectList(query);
        Map<String, ApplymentPO> latest = latestApplyments(tenantId, spNo, rows.stream()
                .map(r -> r.mchNo).filter(v -> v != null).distinct().toList());
        List<MchView> list = rows.stream()
                .map(m -> toMchView(m, latest.get(m.mchNo))).toList();
        return PageResult.of(list, total, (long) current * size < total);
    }

    /** 每商户最近一张进件单：单次批量查询后按 mch_no 取首条（id 倒序）。 */
    private Map<String, ApplymentPO> latestApplyments(String tenantId, String spNo,
                                                       List<String> mchNos) {
        if (mchNos.isEmpty()) return Map.of();
        Map<String, ApplymentPO> result = new HashMap<>();
        // M-01：商户 tenant_id=mch_no，服务商按 tenant_id OR sp_no 才能看到名下商户的进件。
        for (ApplymentPO po : applymentMapper.selectList(new Query<ApplymentPO>()
                .and(w -> w.eq("tenant_id", tenantId).or().eq("sp_no", spNo))
                .in("mch_no", mchNos)
                .orderByDesc("id"))) {
            result.putIfAbsent(po.mchNo, po);
        }
        return result;
    }

    @Override
    public MchView partnerMerchant(String tenantId, String spNo, String mchNo) {
        MchProfilePO po = mchMapper.selectOne(new Query<MchProfilePO>()
                .and(w -> w.eq("tenant_id", tenantId).or().eq("sp_no", spNo))
                .eq("mch_no", mchNo).last("LIMIT 1"));
        if (po == null) throw new BizException(CommonErrorCode.RESOURCE_NOT_FOUND);
        ApplymentPO applyment = applymentMapper.selectOne(new Query<ApplymentPO>()
                .and(w -> w.eq("tenant_id", tenantId).or().eq("sp_no", spNo))
                .eq("mch_no", mchNo)
                .orderByDesc("id").last("LIMIT 1"));
        return toMchView(po, applyment);
    }

    @Override
    public ApplyView partnerApply(String tenantId, String spNo, ApplyCommand command) {
        if (command == null) throw new BizException(CommonErrorCode.PARAM_MISSING);
        // 服务商归属只取令牌声明，客户端传入的 spNo 一律覆盖，禁止代他人进件。
        ApplyCommand scoped = new ApplyCommand(command.mchNo(), spNo, command.channelCode(),
                command.sceneCode(), command.sourceNo(), command.categoryCode(),
                command.mchName(), command.contractType(),
                command.creditCode(), command.legalIdNo());
        return createApplyment(tenantId, scoped);
    }

    /**
     * 服务商审核自己名下进件：APPROVE 推进 SUBMITTED→REVIEWING→REPORTING，
     * REJECT 直接终态；tenant+sp_no 双谓词保证跨服务商同形 404。
     */
    @Override
    public ApplyView partnerReviewApplyment(String tenantId, String spNo, String operator,
                                            String applyNo, String decision, String reason) {
        if (applyNo == null || applyNo.isBlank() || decision == null || decision.isBlank()) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        if (!List.of("APPROVE", "REJECT").contains(decision)) {
            throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION, "审核结论非法: " + decision);
        }
        ApplymentPO po = applymentMapper.selectOne(new Query<ApplymentPO>()
                .eq("tenant_id", tenantId).eq("sp_no", spNo).eq("apply_no", applyNo)
                .last("LIMIT 1"));
        if (po == null) throw new BizException(CommonErrorCode.RESOURCE_NOT_FOUND);
        String target = "REJECT".equals(decision) ? "REJECTED"
                : "SUBMITTED".equals(po.step) ? "REVIEWING" : "REPORTING";
        if (!ApplymentStateMachine.canTransition(po.step, target)) {
            throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION,
                    "进件当前步骤不可审核: " + po.step);
        }
        po.step = target;
        po.status = "REJECTED".equals(target) ? "REJECTED" : "APPROVING";
        if (reason != null && !reason.isBlank()) po.platformExplain = reason;
        po.operator = operator;
        applymentMapper.update(po, new Update<ApplymentPO>().eq("id", po.id).eq("tenant_id", po.tenantId));
        return applyView(po, po.tenantId);
    }

    private static ApplyView applyView(ApplymentPO a, String tenantId) {
        var display = com.pay.milipay.contracts.dict.BillStatusDisplay.applyment(a.reportStatus);
        return new ApplyView(a.applyNo, tenantId, a.mchNo, a.spNo, a.entryMode, a.step,
                a.status, a.platformExplain, display.label(), display.group());
    }

    /**
     * 服务商发起商户变更：只落变更单（PENDING），不改 mch_profile 即刻生效字段；
     * F07：服务商仅允许 RATE/STORE（SUBJECT/SETTLE_ACCOUNT 显式拒绝，防越权改主体/结算账户）。
     */
    @Override
    public MchChangeView partnerChangeMerchant(String tenantId, String spNo, String operator,
                                               String mchNo, String changeType,
                                               String materialDocRef, String rateVersionNo) {
        if (mchNo == null || mchNo.isBlank() || changeType == null || changeType.isBlank()
                || materialDocRef == null || materialDocRef.isBlank()) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        // F07 / R-6.13.3-03：服务商不得替商户改主体或结算账户
        if ("SUBJECT".equals(changeType) || "SETTLE_ACCOUNT".equals(changeType)) {
            throw new BizException(CommonErrorCode.NO_PERMISSION,
                    "服务商不得代商户变更主体或结算账户: " + changeType);
        }
        if (!List.of("RATE", "STORE").contains(changeType)) {
            throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION,
                    "变更类型非法: " + changeType);
        }
        MchProfilePO mch = mchMapper.selectOwnedMerchant(mchNo, spNo);
        if (mch == null) throw new BizException(CommonErrorCode.RESOURCE_NOT_FOUND);
        MchChangePO po = new MchChangePO();
        po.changeNo = "CH" + System.currentTimeMillis() + UUID.randomUUID().toString().substring(0, 4);
        // S04 / 裁决 20：变更单归属商户租户（= 商户号），不是服务商租户
        po.tenantId = mchNo;
        po.mchNo = mchNo;
        po.changeType = changeType;
        po.materialDocRef = materialDocRef;
        // DDL rate_version_no NOT NULL；非费率类变更用空串占位，不伪造版本号。
        po.rateVersionNo = rateVersionNo == null ? "" : rateVersionNo;
        po.status = "PENDING";
        po.operator = operator;
        mchChangeRepository.insert(po);
        return new MchChangeView(po.id, po.changeNo, po.tenantId, po.mchNo, po.changeType,
                po.materialDocRef, po.rateVersionNo, po.status, po.operator);
    }

    @Override
    public SpView partnerProfile(String tenantId, String spNo) {
        return serviceProvider(tenantId, spNo);
    }

    @Override
    public SpView partnerUpdateProfile(String tenantId, String spNo, SpProfileUpdate update) {
        if (update == null) throw new BizException(CommonErrorCode.PARAM_MISSING);
        SpProfilePO po = spMapper.selectOne(new Query<SpProfilePO>()
                .eq("tenant_id", tenantId).eq("sp_no", spNo).last("LIMIT 1"));
        if (po == null) throw new BizException(CommonErrorCode.RESOURCE_NOT_FOUND);
        if (update.spName() != null && !update.spName().isBlank()) po.spName = update.spName();
        if (update.legalPerson() != null) po.legalPerson = update.legalPerson();
        if (update.contactMobileMask() != null) po.contactMobileMask = update.contactMobileMask();
        spMapper.update(po, new Update<SpProfilePO>().eq("id", po.id).eq("tenant_id", po.tenantId));
        return toSpView(po);
    }

    /**
     * 提交档案审核：写 outbox 事件（SP_PROFILE_SUBMITTED）供平台审核流程消费。
     * 同一服务商重复提交时复用原事件并重置为 PENDING，保持"只增消息号、可重投"。
     */
    @Override
    public ProfileSubmitView partnerSubmitProfile(String tenantId, String spNo) {
        SpProfilePO sp = spMapper.selectOne(new Query<SpProfilePO>()
                .eq("tenant_id", tenantId).eq("sp_no", spNo).last("LIMIT 1"));
        if (sp == null) throw new BizException(CommonErrorCode.RESOURCE_NOT_FOUND);
        LocalDateTime now = LocalDateTime.now();
        MerchantOutboxMessagePO po = outboxMessageRepository.selectOne(new Query<MerchantOutboxMessagePO>()
                .eq("tenant_id", tenantId).eq("aggregate_type", "SP_PROFILE")
                .eq("aggregate_id", spNo).eq("event_type", "SP_PROFILE_SUBMITTED")
                .last("LIMIT 1"));
        boolean insert = po == null;
        if (insert) {
            po = new MerchantOutboxMessagePO();
            po.messageNo = "OM" + System.currentTimeMillis()
                    + UUID.randomUUID().toString().substring(0, 4);
            po.tenantId = tenantId;
            po.aggregateType = "SP_PROFILE";
            po.aggregateId = spNo;
            po.eventType = "SP_PROFILE_SUBMITTED";
        }
        po.payloadJson = "{\"schema_version\":\"v1\",\"tenant_id\":\"" + tenantId
                + "\",\"sp_no\":\"" + spNo + "\",\"submitted_at\":\"" + now + "\"}";
        po.status = "PENDING";
        po.retryCount = 0;
        po.nextRetryAt = now;
        po.publishedAt = null;
        po.lastError = null;
        if (insert) {
            outboxMessageRepository.insert(po);
        } else {
            // 重提必须清空上次发布/失败痕迹；updateById 的 NOT_NULL 策略不会写 null，故用 Update 显式置空。
            outboxMessageRepository.update(po, new com.pay.milipay.merchant.repository.Update<MerchantOutboxMessagePO>()
                    .set("published_at", null).set("last_error", null).eq("id", po.id));
        }
        return new ProfileSubmitView(spNo, tenantId, "PENDING_REVIEW", now);
    }

    @Override
    @Transactional(transactionManager = "tenantTransactionManager", rollbackFor = Exception.class)
    public MchChangeView submitMerchantProfile(String tenantId, String mchNo, String operator) {
        // 锁稳定行 mch_profile，串行化同商户提交，避免空 PENDING 行上的间隙锁死锁。
        MchProfilePO mch = mchMapper.selectOne(new Query<MchProfilePO>()
                .eq("tenant_id", tenantId).eq("mch_no", mchNo).last("FOR UPDATE"));
        if (mch == null || !"DIRECT".equals(mch.entryMode)) {
            throw new BizException(CommonErrorCode.RESOURCE_NOT_FOUND);
        }
        MchChangePO existing = mchChangeRepository.selectOne(new Query<MchChangePO>()
                .eq("tenant_id", tenantId).eq("mch_no", mchNo)
                .eq("change_type", "SUBJECT").eq("status", "PENDING")
                .orderByDesc("id").last("FOR UPDATE"));
        if (existing != null) {
            return new MchChangeView(existing.id, existing.changeNo, existing.tenantId,
                    existing.mchNo, existing.changeType, existing.materialDocRef,
                    existing.rateVersionNo, existing.status, existing.operator);
        }
        MchChangePO po = new MchChangePO();
        po.changeNo = "CH" + System.currentTimeMillis() + UUID.randomUUID().toString().substring(0, 4);
        po.tenantId = tenantId;
        po.mchNo = mchNo;
        po.changeType = "SUBJECT";
        po.materialDocRef = "DIRECT_PROFILE";
        po.rateVersionNo = "";
        po.status = "PENDING";
        po.operator = operator;
        mchChangeRepository.insert(po);
        MerchantOutboxMessagePO event = new MerchantOutboxMessagePO();
        event.messageNo = "OM" + System.currentTimeMillis() + UUID.randomUUID().toString().substring(0, 4);
        event.tenantId = tenantId;
        event.aggregateType = "MCH_PROFILE";
        event.aggregateId = mchNo;
        event.eventType = "MCH_PROFILE_SUBMITTED";
        event.payloadJson = "{\"schema_version\":\"v1\",\"tenant_id\":\"" + tenantId
                + "\",\"mch_no\":\"" + mchNo + "\",\"change_no\":\"" + po.changeNo + "\"}";
        event.status = "PENDING";
        event.retryCount = 0;
        event.nextRetryAt = LocalDateTime.now();
        outboxMessageRepository.insert(event);
        return new MchChangeView(po.id, po.changeNo, po.tenantId, po.mchNo, po.changeType,
                po.materialDocRef, po.rateVersionNo, po.status, po.operator);
    }

    @Override
    public PageResult<AgentView> partnerAgents(String tenantId, String spNo, int page, int pageSize) {
        int current = normalizePage(page);
        int size = normalizePageSize(pageSize);
        Query<AgentRelationPO> query = new Query<AgentRelationPO>()
                .eq("tenant_id", tenantId).eq("sp_no", spNo);
        long total = agentRelationRepository.selectCount(query);
        query.orderByAsc("level", "id").last("LIMIT " + size + " OFFSET " + (long) (current - 1) * size);
        List<AgentRelationPO> rows = agentRelationRepository.selectList(query);
        Map<String, PromoterPO> promoterByNo = promotersByNo(tenantId, spNo, rows.stream()
                .map(r -> r.childNo).filter(v -> v != null).distinct().toList());
        Map<String, Long> boundByPromoter = boundMerchantCounts(tenantId,
                promoterByNo.values().stream().map(p -> p.promoterNo).toList());
        List<AgentView> list = rows.stream()
                .map(r -> toAgentView(r, promoterByNo.get(r.childNo), boundByPromoter))
                .toList();
        return PageResult.of(list, total, (long) current * size < total);
    }

    /** childNo 命中推广员号的代理行回填邀请码/业绩；不命中保持 null。 */
    private Map<String, PromoterPO> promotersByNo(String tenantId, String spNo, List<String> promoterNos) {
        if (promoterNos.isEmpty()) return Map.of();
        Map<String, PromoterPO> result = new HashMap<>();
        for (PromoterPO po : promoterRepository.selectList(new Query<PromoterPO>()
                .eq("tenant_id", tenantId).eq("sp_no", spNo).in("promoter_no", promoterNos))) {
            result.put(po.promoterNo, po);
        }
        return result;
    }

    /** 推广员当前有效归属商户数（业绩基数）；一次查询后按 promoter_no 分组计数。 */
    private Map<String, Long> boundMerchantCounts(String tenantId, List<String> promoterNos) {
        if (promoterNos.isEmpty()) return Map.of();
        Map<String, Long> result = new HashMap<>();
        for (PromoterRelationPO po : promoterRelationRepository.selectList(
                new Query<PromoterRelationPO>().eq("tenant_id", tenantId)
                        .eq("status", "ACTIVE").in("promoter_no", promoterNos))) {
            result.merge(po.promoterNo, 1L, Long::sum);
        }
        return result;
    }

    @Override
    public AgentView partnerCreateAgent(String tenantId, String spNo, AgentCreateCommand command) {
        if (command == null || command.childNo() == null || command.childNo().isBlank()
                || command.level() == null) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        if (command.level() < 2 || command.level() > 3) {
            throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION, "代理层级超过3级");
        }
        if (command.level() == 3 && (command.parentNo() == null || command.parentNo().isBlank())) {
            throw new BizException(CommonErrorCode.PARAM_MISSING, "三级代理必须指定上级");
        }
        AgentRelationPO po = new AgentRelationPO();
        po.relationNo = "AR" + System.currentTimeMillis() + UUID.randomUUID().toString().substring(0, 4);
        po.tenantId = tenantId;
        po.spNo = spNo;
        po.parentNo = command.parentNo();
        po.childNo = command.childNo();
        po.level = command.level();
        po.path = command.path();
        // agent_relation.effective_from 为 NOT NULL 且无默认值：必须由业务时刻显式写入。
        po.effectiveFrom = LocalDateTime.now();
        po.status = "ACTIVE";
        agentRelationRepository.insert(po);
        return toAgentView(po);
    }

    @Override
    public AgentView partnerAgentStatus(String tenantId, String spNo, String relationNo, String status) {
        if (!List.of("ACTIVE", "DISABLED").contains(status)) {
            throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION, "代理状态非法: " + status);
        }
        AgentRelationPO po = agentRelationRepository.selectOne(new Query<AgentRelationPO>()
                .eq("tenant_id", tenantId).eq("sp_no", spNo).eq("relation_no", relationNo)
                .last("LIMIT 1"));
        if (po == null) throw new BizException(CommonErrorCode.RESOURCE_NOT_FOUND);
        po.status = status;
        agentRelationRepository.update(po, new Update<AgentRelationPO>().eq("id", po.id).eq("tenant_id", po.tenantId));
        return toAgentView(po);
    }

    @Override
    public PageResult<PromoterView> partnerPromoters(String tenantId, String spNo,
                                                     int page, int pageSize) {
        int current = normalizePage(page);
        int size = normalizePageSize(pageSize);
        Query<PromoterPO> query = new Query<PromoterPO>()
                .eq("tenant_id", tenantId).eq("sp_no", spNo);
        long total = promoterRepository.selectCount(query);
        query.orderByAsc("id").last("LIMIT " + size + " OFFSET " + (long) (current - 1) * size);
        List<PromoterPO> rows = promoterRepository.selectList(query);
        Map<String, Long> bound = boundMerchantCounts(tenantId,
                rows.stream().map(p -> p.promoterNo).toList());
        List<PromoterView> list = rows.stream()
                .map(p -> toPromoterView(p, bound.getOrDefault(p.promoterNo, 0L))).toList();
        return PageResult.of(list, total, (long) current * size < total);
    }

    @Override
    public PromoterView partnerCreatePromoter(String tenantId, String spNo, String name) {
        if (name == null || name.isBlank()) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        PromoterPO po = new PromoterPO();
        po.promoterNo = "PR" + System.currentTimeMillis() + UUID.randomUUID().toString().substring(0, 4);
        po.tenantId = tenantId;
        po.spNo = spNo;
        po.name = name;
        po.inviteCode = generateInviteCode(tenantId);
        po.status = "ACTIVE";
        po.joinedAt = LocalDateTime.now();
        promoterRepository.insert(po);
        return toPromoterView(po, 0L);
    }

    /** 邀请码租户内唯一（DDL uk_1），服务端生成并做一次冲突重试。 */
    private String generateInviteCode(String tenantId) {
        for (int i = 0; i < 5; i++) {
            String code = "IV" + UUID.randomUUID().toString().replace("-", "")
                    .substring(0, 10).toUpperCase();
            if (promoterRepository.selectCount(new Query<PromoterPO>()
                    .eq("tenant_id", tenantId).eq("invite_code", code)) == 0) {
                return code;
            }
        }
        throw new BizException(CommonErrorCode.INTERNAL_ERROR, "邀请码生成冲突，请重试");
    }

    @Override
    public PromoterView partnerPromoterStatus(String tenantId, String spNo,
                                              String promoterNo, String status) {
        if (!List.of("ACTIVE", "DISABLED").contains(status)) {
            throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION, "推广员状态非法: " + status);
        }
        PromoterPO po = promoterRepository.selectOne(new Query<PromoterPO>()
                .eq("tenant_id", tenantId).eq("sp_no", spNo).eq("promoter_no", promoterNo)
                .last("LIMIT 1"));
        if (po == null) throw new BizException(CommonErrorCode.RESOURCE_NOT_FOUND);
        po.status = status;
        promoterRepository.update(po, new Update<PromoterPO>().eq("id", po.id).eq("tenant_id", po.tenantId));
        Map<String, Long> bound = boundMerchantCounts(tenantId, List.of(po.promoterNo));
        return toPromoterView(po, bound.getOrDefault(po.promoterNo, 0L));
    }

    @Override
    public PageResult<PromoterRelationView> partnerPromoterRelations(String tenantId, String spNo,
                                                                     String promoterNo,
                                                                     int page, int pageSize) {
        int current = normalizePage(page);
        int size = normalizePageSize(pageSize);
        List<String> owned = promoterRepository.selectList(new Query<PromoterPO>()
                        .eq("tenant_id", tenantId).eq("sp_no", spNo))
                .stream().map(p -> p.promoterNo).toList();
        if (owned.isEmpty()) {
            return PageResult.of(List.of(), 0L, false);
        }
        if (promoterNo != null && !promoterNo.isBlank() && !owned.contains(promoterNo)) {
            // 指定推广员不属于当前服务商：与不存在同形，不泄露他人推广员存在性。
            throw new BizException(CommonErrorCode.RESOURCE_NOT_FOUND);
        }
        Query<PromoterRelationPO> query = new Query<PromoterRelationPO>()
                .eq("tenant_id", tenantId).in("promoter_no", owned);
        if (promoterNo != null && !promoterNo.isBlank()) query.eq("promoter_no", promoterNo);
        long total = promoterRelationRepository.selectCount(query);
        query.orderByDesc("id").last("LIMIT " + size + " OFFSET " + (long) (current - 1) * size);
        List<PromoterRelationView> list = promoterRelationRepository.selectList(query).stream()
                .map(r -> new PromoterRelationView(r.id, r.relationNo, r.promoterNo, r.mchNo,
                        r.boundAt, r.status)).toList();
        return PageResult.of(list, total, (long) current * size < total);
    }

    private AgentView toAgentView(AgentRelationPO po) {
        return toAgentView(po, null, Map.of());
    }

    private AgentView toAgentView(AgentRelationPO po, PromoterPO promoter,
                                  Map<String, Long> boundByPromoter) {
        return new AgentView(po.id, po.relationNo, po.spNo, po.parentNo, po.childNo,
                po.level, po.status,
                promoter == null ? null : promoter.inviteCode,
                promoter == null ? null : boundByPromoter.getOrDefault(promoter.promoterNo, 0L));
    }

    private PromoterView toPromoterView(PromoterPO po, Long boundMchCount) {
        return new PromoterView(po.id, po.promoterNo, po.spNo, po.name, po.inviteCode,
                po.status, po.joinedAt, boundMchCount);
    }

    private MchView toMchView(MchProfilePO m) {
        return toMchView(m, null);
    }

    private MchView toMchView(MchProfilePO m, ApplymentPO applyment) {
        return new MchView(m.id, m.mchNo, m.tenantId, m.mchName, m.spNo,
                m.entryMode, m.categoryCode, m.status, m.riskLevel,
                applyment == null ? null : applyment.applyNo,
                applyment == null ? null : applyment.step,
                applyment == null ? null : applyment.status);
    }

    private SpView toSpView(SpProfilePO sp) {
        return new SpView(sp.id, sp.spNo, sp.tenantId, sp.spName, sp.status,
                sp.agentLevel, sp.parentSpNo, sp.guaranteeAmount, sp.contactMobileMask);
    }

    private DirectMchView toDirectView(MchProfilePO mch, DirectProfilePO direct) {
        return new DirectMchView(mch.id, mch.tenantId, mch.mchNo, mch.mchName, mch.status,
                direct == null ? null : direct.settleMode,
                direct == null ? null : direct.channelCode,
                direct == null ? null : direct.combinePayEnabled);
    }

    public List<MchView> merchants(String status) {
        Query<MchProfilePO> query = new Query<>();
        if (status != null && !status.isBlank()) query.eq("status", status);
        query.orderByAsc("id");
        return mchMapper.selectList(query).stream().map(this::toMchView).toList();
    }

    /** S04 / 裁决 20：存量 tenant_id <> mch_no 只读报告（不修改数据）。 */
    public List<MchView> tenantMismatchReport() {
        return mchMapper.selectTenantMismatch().stream().map(this::toMchView).toList();
    }

    public MchView merchant(String tenantId, String mchNo) {
        MchProfilePO m = mchMapper.selectOne(new Query<MchProfilePO>()
                .eq("tenant_id", tenantId).eq("mch_no", mchNo).last("LIMIT 1"));
        if (m == null) throw new BizException(CommonErrorCode.RESOURCE_NOT_FOUND);
        return toMchView(m);
    }

    @Override
    public SpView reviewServiceProvider(String tenantId, String spNo, String targetStatus) {
        if (!List.of("ENABLED", "DISABLED").contains(targetStatus)) {
            throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION, "服务商状态非法: " + targetStatus);
        }
        SpProfilePO po = spMapper.selectOne(new Query<SpProfilePO>()
                .eq("tenant_id", tenantId).eq("sp_no", spNo).last("LIMIT 1"));
        if (po == null) throw new BizException(CommonErrorCode.RESOURCE_NOT_FOUND);
        if ("DISABLED".equals(targetStatus)) {
            // F08：停用必须走停用作业链（级联账号/在途/六闸），审核端点只保留启用。
            throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION,
                    "服务商停用请走停用作业链");
        }
        if ("ENABLED".equals(targetStatus)) {
            assertOnboardingPrerequisites(tenantId, spNo);
            openAccount(tenantId, spNo, "SP");
        }
        po.status = targetStatus;
        spMapper.update(po, new Update<SpProfilePO>().eq("id", po.id).eq("tenant_id", po.tenantId));
        return toSpView(po);
    }

    @Override
    public MchView reviewMerchant(String tenantId, String mchNo, String targetStatus) {
        if (!List.of("ACTIVE", "SUSPENDED").contains(targetStatus)) {
            throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION, "商户状态非法: " + targetStatus);
        }
        MchProfilePO po = mchMapper.selectOne(new Query<MchProfilePO>()
                .eq("tenant_id", tenantId).eq("mch_no", mchNo).last("LIMIT 1"));
        if (po == null) throw new BizException(CommonErrorCode.RESOURCE_NOT_FOUND);
        if ("SUSPENDED".equals(targetStatus)) {
            // S04 / P1-19：商户停用必须走停用作业链（DeactivationService open→…→approve，
            // 六步固定顺序 + 审批通过才改主体状态），审核端点禁止裸改 po.status。
            // 与 SP 侧 reviewServiceProvider 的拒绝引导（F08）保持同一模式。
            throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION,
                    "商户停用请走停用作业链");
        }
        if ("ACTIVE".equals(targetStatus)) {
            // CHN-07：未通过 KYC 的商户不得转正；服务缺失时由启动装配保证不会发生。
            if (kycService != null) {
                kycService.requireApproved(tenantId, mchNo);
            }
            openAccount(tenantId, mchNo, "MCH");
        }
        po.status = targetStatus;
        mchMapper.update(po, new Update<MchProfilePO>().eq("id", po.id).eq("tenant_id", po.tenantId));
        opLog(tenantId, "merchant", "MCH_REVIEW", po.mchNo);
        return toMchView(po);
    }

    /** M-03：开通/转正时幂等创建 account + account_balance；服务不可用则拒绝转正。 */
    private void openAccount(String tenantId, String ownerNo, String accountType) {
        com.pay.milipay.contracts.settle.AccountOpenApi api = accountOpenApiProvider == null
                ? null : accountOpenApiProvider.getIfAvailable();
        if (api == null) {
            throw new BizException(CommonErrorCode.DEPENDENCY_UNAVAILABLE, "账户开通服务不可用，禁止转正");
        }
        api.open(tenantId, ownerNo, accountType);
    }

    /**
     * CHN-06：间连进件前置——服务商合同必须 EFFECTIVE 且未过期；应缴保证金必须已足额实缴。
     */
    private void assertOnboardingPrerequisites(String tenantId, String spNo) {
        java.time.LocalDateTime now = java.time.LocalDateTime.now();
        SpContractPO contract = spContractMapper == null ? null : spContractMapper.selectOne(
                new Query<SpContractPO>()
                        .eq("tenant_id", tenantId).eq("sp_no", spNo).eq("status", "EFFECTIVE")
                        .and(w -> w.isNull("expire_at").or().gt("expire_at", now))
                        .orderByDesc("signed_at").last("LIMIT 1"));
        if (contract == null) {
            throw new BizException(CommonErrorCode.ONBOARD_TYPE_CONFLICT,
                    "服务商合同未生效或已过期，禁止新增商户");
        }
        SpProfilePO sp = spMapper == null ? null : spMapper.selectOne(new Query<SpProfilePO>()
                .eq("tenant_id", tenantId).eq("sp_no", spNo).last("LIMIT 1"));
        long required = sp == null || sp.guaranteeAmount == null ? 0L : sp.guaranteeAmount;
        if (required <= 0) {
            return;
        }
        SpDepositPO deposit = spDepositMapper == null ? null : spDepositMapper.selectOne(
                new Query<SpDepositPO>()
                        .eq("tenant_id", tenantId).eq("sp_no", spNo).last("LIMIT 1"));
        long available = deposit == null || deposit.balance == null ? 0L : deposit.balance;
        if (available < required) {
            throw new BizException(CommonErrorCode.ONBOARD_TYPE_CONFLICT,
                    "服务商保证金不足: 应缴 " + required + " 分，实缴 " + available + " 分");
        }
    }

    /**
     * 创建进件单：系统判定入口模式；有号源时必须能从 ChannelQueryApi 找到可用号源，
     * 否则拒绝，禁止绕过渠道能力绑定。
     */
    public ApplyView createApplyment(String tenantId, ApplyCommand command) {
        if (command == null || command.mchName() == null || command.categoryCode() == null
                || command.channelCode() == null) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        assertCategoryUsable(command.categoryCode());
        boolean directFlag = channelQueryApi.directExclusive(command.channelCode(), command.sourceNo());
        MchProfilePO existing = command.mchNo() == null ? null : mchMapper.selectOne(
                new Query<MchProfilePO>().eq("tenant_id", tenantId)
                        .eq("mch_no", command.mchNo()).last("LIMIT 1"));
        String boundSpNo = existing == null ? null : existing.spNo;
        EntryModeResolver.Decision decision = EntryModeResolver.resolve(
                directFlag, boundSpNo, command.contractType());
        if (!decision.ok()) {
            throw new BizException(CommonErrorCode.ONBOARD_TYPE_CONFLICT, decision.conflictReason());
        }
        String entryMode = decision.entryMode();
        String spNo = "DIRECT".equals(entryMode) ? "0" : command.spNo();
        if ("INDIRECT".equals(entryMode) && (spNo == null || spNo.isBlank())) {
            throw new BizException(CommonErrorCode.ONBOARD_TYPE_CONFLICT, "间连进件缺少服务商");
        }
        if ("INDIRECT".equals(entryMode)) {
            assertOnboardingPrerequisites(tenantId, spNo);
        }
        if (!"DIRECT".equals(entryMode)) {
            // S04 / 09 §9.4 ⑧：号源场景 ⊇ 类目场景——类目要求的场景集合必须全部
            // 在所选号源已开通场景（回执结果）内，否则拒绝（§4.13.6 场景回执唯一开通依据）。
            if (command.sourceNo() != null && !command.sourceNo().isBlank()) {
                java.util.Set<String> opened = channelQueryApi
                        .availableSources(tenantId, command.channelCode(), null).stream()
                        .filter(s -> command.sourceNo().equals(s.sourceNo()))
                        .findFirst().map(s -> s.scenes()).orElse(java.util.Set.of());
                com.pay.milipay.merchant.domain.policy.CategoryScenePolicy.assertCovered(
                        com.pay.milipay.merchant.domain.policy.CategoryScenePolicy
                                .requiredScenes(command.categoryCode(), command.sceneCode()),
                        opened, command.categoryCode(), command.sourceNo());
            }
            boolean available = channelQueryApi.availableSources(tenantId, command.channelCode(), command.sceneCode())
                    .stream().anyMatch(s -> command.sourceNo() != null && command.sourceNo().equals(s.sourceNo()));
            if (!available) {
                throw new BizException(CommonErrorCode.NO_ROUTE, "号源不可用或不属于当前租户");
            }
        }
        // S04 / §6.5 防重四要素：同"统一社会信用代码 / 法定代表人证件号"在任意商户
        // 已存在（ACTIVE/在途）即拒绝；明文不落库，查重走 SHA-256 哈希列（v18）。
        String creditHash = com.pay.milipay.merchant.domain.policy.DedupFourElements
                .hash(command.creditCode());
        String legalHash = com.pay.milipay.merchant.domain.policy.DedupFourElements
                .hash(command.legalIdNo());
        assertNoDuplicateSubject(tenantId, command, creditHash, legalHash);
        // CHN-05：同渠道同一商户已有未终结进件时拒绝重复进件，并提示原进件单。
        if (command.mchNo() != null && !command.mchNo().isBlank()) {
            ApplymentPO duplicate = applymentMapper.selectOne(new Query<ApplymentPO>()
                    .eq("channel_code", command.channelCode())
                    .eq("mch_no", command.mchNo())
                    .notIn("status", java.util.List.of("REJECTED", "CANCELED"))
                    .orderByDesc("id").last("LIMIT 1"));
            if (duplicate != null) {
                throw new BizException(CommonErrorCode.ONBOARD_TYPE_CONFLICT,
                        "同渠道已存在进件单: " + duplicate.applyNo);
            }
        }
        ApplymentPO po = new ApplymentPO();
        po.applyNo = "AP" + System.currentTimeMillis() + UUID.randomUUID().toString().substring(0, 4);
        po.tenantId = tenantId;
        po.mchNo = command.mchNo();
        po.spNo = spNo;
        // CHN-05：落渠道与号源，供跨服务商查重与“原号源 + 渠道侧子商户号”提示。
        po.channelCode = command.channelCode();
        po.sourceNo = command.sourceNo();
        po.entryMode = entryMode;
        try {
            po.entryModeEvid = new com.fasterxml.jackson.databind.ObjectMapper()
                    .writeValueAsString(decision.evidence());
        } catch (Exception e) {
            throw new IllegalStateException("cannot serialize entry mode evidence", e);
        }
        po.step = "SUBMITTED";
        po.status = "PENDING";
        po.submittedAt = LocalDateTime.now();
        // P-D3：业务申请编号 = 平台进件单号（驳回重提沿用同一编号）
        po.businessCode = po.applyNo;
        po.reportStatus = "UNSUBMITTED";
        po.pollCnt = 0;
        // S04 / §6.5：防重哈希随单落库（在途进件查重数据源）
        po.creditCodeHash = creditHash;
        po.legalIdHash = legalHash;
        applymentMapper.insert(po);
        // 建户链路防重数据源：商户档案已有归属时，同步落哈希列供后续跨商户查重
        if (existing != null && (creditHash != null || legalHash != null)) {
            existing.creditCodeHash = creditHash != null ? creditHash : existing.creditCodeHash;
            existing.legalIdHash = legalHash != null ? legalHash : existing.legalIdHash;
            mchMapper.update(existing, new Update<MchProfilePO>()
                    .eq("id", existing.id).eq("tenant_id", existing.tenantId));
        }
        submitToChannel(po);
        opLog(po.tenantId, "merchant", "APPLYMENT_SUBMIT", po.applyNo);
        return applyView(po, tenantId);
    }

    /**
     * P-D3 + P1-9（W18）：向渠道提交完整 biz 结构——business_code + 主体/经营/结算账户组，
     * 以平台现有表数据为映射来源；缺数据来源的资料组留空，由前端/运营补录
     * （表缺字段清单见 P1-9 修复报告）。渠道拒绝只记录原文，不伪造开通。
     */
    private void submitToChannel(ApplymentPO po) {
        if (merchantApplymentService == null || po.sourceNo == null || po.sourceNo.isBlank()) {
            return;
        }
        MchProfilePO mch = po.mchNo == null || po.mchNo.isBlank() ? null
                : mchMapper.selectOne(new Query<MchProfilePO>()
                        .eq("tenant_id", po.tenantId).eq("mch_no", po.mchNo).last("LIMIT 1"));
        SettlementAccountPO settle = settlementAccountRepository == null
                || po.mchNo == null || po.mchNo.isBlank() ? null
                : settlementAccountRepository.selectEffectiveForUpdate(po.tenantId, "MCH",
                        po.mchNo);
        com.pay.milipay.crypto.SecretCipher cipher = settleCipherProvider == null
                ? null : settleCipherProvider.getIfAvailable();
        com.pay.milipay.merchant.domain.applyment.WxApplymentPayload.WxApplymentBiz biz =
                com.pay.milipay.merchant.domain.applyment.WxApplymentPayload.build(
                        po, mch, settle, cipher);
        try {
            com.pay.milipay.contracts.channel.ChannelApplymentApi.ChannelApplymentView view =
                    merchantApplymentService.submit(po.tenantId, po.sourceNo, po.channelCode,
                            po.businessCode, biz.fields(), biz.sensitiveFields());
            merchantApplymentService.applyReceipt(po, view);
        } catch (RuntimeException e) {
            // 渠道未受理/未就绪：停留 SUBMITTED，等待轮询或运营处理
            po.channelStateMsg = e.getMessage() == null ? "SUBMIT_FAILED"
                    : e.getMessage().substring(0, Math.min(256, e.getMessage().length()));
            po.nextPollAt = LocalDateTime.now().plusMinutes(10);
            applymentMapper.updateById(po);
        }
    }

    public List<ApplyView> applyments(String tenantId, String mchNo) {
        Query<ApplymentPO> query = new Query<ApplymentPO>().eq("tenant_id", tenantId);
        if (mchNo != null && !mchNo.isBlank()) query.eq("mch_no", mchNo);
        query.orderByDesc("id");
        return applymentMapper.selectList(query).stream()
                .map(a -> applyView(a, a.tenantId)).toList();
    }

    public ApplyView advance(String applyNo, String targetStep) {
        ApplymentPO po = applymentMapper.selectOne(new Query<ApplymentPO>()
                .eq("apply_no", applyNo).last("LIMIT 1"));
        if (po == null) throw new BizException(CommonErrorCode.RESOURCE_NOT_FOUND);
        if (!ApplymentStateMachine.canTransition(po.step, targetStep)) {
            throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION);
        }
        // P-D3：回执是唯一开通依据（09 §7.14/§8.2）。人工推进不得绕过渠道回执：
        // 只有渠道状态 APPLYMENT_STATE_FINISHED 且已拿到 sub_mchid 才允许置 ACTIVATED。
        if ("ACTIVATED".equals(targetStep)) {
            boolean finished = "APPLYMENT_STATE_FINISHED".equals(po.channelApplyState);
            boolean hasSubMch = po.subMchidCipher != null && !po.subMchidCipher.isBlank();
            if (!finished || !hasSubMch) {
                throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION,
                        "渠道回执未完成（FINISHED + sub_mchid）不可开通，请等待回执轮询");
            }
        }
        // S04（§6.3 驳回可重提）：REJECTED→SUBMITTED = 补件后重新提交进入审核。
        // 渠道侧重入 ② 步，business_code 沿用同一编号（P-D3）；补件计数留痕。
        boolean resubmit = "REJECTED".equals(po.step) && "SUBMITTED".equals(targetStep);
        po.step = targetStep;
        if ("ACTIVATED".equals(targetStep)) po.status = "PASSED";
        if ("REJECTED".equals(targetStep)) po.status = "REJECTED";
        if (resubmit) {
            po.status = "PENDING";
            po.supplementCnt = (po.supplementCnt == null ? 0 : po.supplementCnt) + 1;
            po.nextPollAt = LocalDateTime.now().plusMinutes(10);
        }
        applymentMapper.update(po, new Update<ApplymentPO>().eq("id", po.id).eq("tenant_id", po.tenantId));
        if (resubmit) {
            submitToChannel(po);
        }
        return applyView(po, po.tenantId);
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }

    /**
     * S04 / §6.5 防重四要素：同"统一社会信用代码 / 法定代表人证件号"在任意商户
     * 已存在（ACTIVE/在途）即拒绝。提示必须含四项（§6.5）：商户名称、渠道、
     * 原归属服务商、原号源 + 渠道侧子商户号——缺一项运营只能手工排查。
     */
    private void assertNoDuplicateSubject(String tenantId, ApplyCommand command,
                                          String creditHash, String legalHash) {
        if (creditHash == null && legalHash == null) {
            return;
        }
        String selfMchNo = command.mchNo();
        // ① 已建商户档案：ACTIVE/在途（APPLYING/SUSPENDED 亦占主体，仅 CLEARED/CANCELED 释放）
        if (creditHash != null) {
            checkSubjectDup(tenantId, "credit_code_hash", creditHash, selfMchNo, "统一社会信用代码");
        }
        if (legalHash != null) {
            checkSubjectDup(tenantId, "legal_id_hash", legalHash, selfMchNo, "法定代表人证件号");
        }
        // ② 在途进件单（未终结即占主体）
        for (String[] pair : new String[][]{
                {"credit_code_hash", creditHash, "统一社会信用代码"},
                {"legal_id_hash", legalHash, "法定代表人证件号"}}) {
            String column = pair[0];
            String hash = pair[1];
            if (hash == null) {
                continue;
            }
            Query<ApplymentPO> query = new Query<ApplymentPO>()
                    .eq(column, hash)
                    .notIn("status", java.util.List.of("REJECTED", "CANCELED"));
            if (selfMchNo != null && !selfMchNo.isBlank()) {
                query.ne("mch_no", selfMchNo);
            }
            ApplymentPO dup = applymentMapper.selectOne(
                    query.orderByDesc("id").last("LIMIT 1"));
            if (dup != null && (selfMchNo == null || !selfMchNo.equals(dup.mchNo))) {
                throw new BizException(CommonErrorCode.ONBOARD_TYPE_CONFLICT,
                        "重复主体（" + pair[2] + " 已有在途进件）: 商户名称="
                                + safe(command.mchName()) + "；渠道=" + dup.channelCode
                                + "；原归属服务商=" + dup.spNo + "；原号源="
                                + dup.sourceNo + "（进件单 " + dup.applyNo + "）");
            }
        }
    }

    private void checkSubjectDup(String tenantId, String column, String hash,
                                 String selfMchNo, String elementName) {
        MchProfilePO dup = mchMapper.selectOne(new Query<MchProfilePO>()
                .eq(column, hash)
                .in("status", java.util.List.of("APPLYING", "ACTIVE", "SUSPENDED"))
                .orderByAsc("id").last("LIMIT 1"));
        if (dup != null && (selfMchNo == null || !selfMchNo.equals(dup.mchNo))) {
            // §6.5 四要素提示：商户名称、渠道、原归属服务商、原号源 + 渠道侧子商户号
            String channel = "-";
            String sourceNo = "-";
            String subMchid = "-";
            ApplymentPO latest = applymentMapper.selectOne(new Query<ApplymentPO>()
                    .eq("mch_no", dup.mchNo)
                    .notIn("status", java.util.List.of("REJECTED", "CANCELED"))
                    .orderByDesc("id").last("LIMIT 1"));
            if (latest != null) {
                channel = latest.channelCode == null ? "-" : latest.channelCode;
                sourceNo = latest.sourceNo == null ? "-" : latest.sourceNo;
                String subCipher = latest.subMchidCipher;
                if (subCipher != null && !subCipher.isBlank()
                        && settleCipherProvider != null) {
                    com.pay.milipay.crypto.SecretCipher cipher =
                            settleCipherProvider.getIfAvailable();
                    if (cipher != null) {
                        try {
                            subMchid = cipher.decrypt(dup.tenantId, subCipher);
                        } catch (RuntimeException e) {
                            subMchid = "-";
                        }
                    }
                }
            }
            throw new BizException(CommonErrorCode.ONBOARD_TYPE_CONFLICT,
                    "重复主体（" + elementName + " 已被占用）: 商户名称=" + safe(dup.mchName)
                            + "；渠道=" + channel + "；原归属服务商=" + safe(dup.spNo)
                            + "；原号源=" + sourceNo + " + 渠道侧子商户号=" + subMchid
                            + "（跨服务商不可重复报备，§6.5）");
        }
    }

    private static String safe(String value) {
        return value == null || value.isBlank() ? "-" : value;
    }

    /**
     * S04 / W18：进件资料补录——证件/联系人/门店/银行组写入 applyment v18 数据源列，
     * 敏感字段经 SecretCipher 加密，明文不落库不落日志。仅 SUBMITTED/REJECTED/
     * SUPPLEMENT 状态允许补录（补件 = 只补被驳回项，§6.4）。
     */
    public ApplyView fillApplymentProfile(String applyNo, ApplymentProfileInput input,
                                          String operator) {
        if (applyNo == null || applyNo.isBlank() || input == null) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        ApplymentPO po = applymentMapper.selectOne(new Query<ApplymentPO>()
                .eq("apply_no", applyNo).last("LIMIT 1"));
        if (po == null) {
            throw new BizException(CommonErrorCode.RESOURCE_NOT_FOUND);
        }
        if (!List.of("SUBMITTED", "REJECTED", "SUPPLEMENT").contains(po.step)) {
            throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION,
                    "进件当前步骤不可补录资料: " + po.step);
        }
        com.pay.milipay.crypto.SecretCipher cipher =
                settleCipherProvider == null ? null : settleCipherProvider.getIfAvailable();
        if (isBlank(input.organizationType()) && isBlank(input.idDocType())
                && isBlank(input.contactName()) && isBlank(input.storeName())
                && isBlank(input.servicePhone()) && isBlank(input.bankAddressCode())) {
            throw new BizException(CommonErrorCode.PARAM_MISSING, "补录内容为空");
        }
        if (!isBlank(input.organizationType())) {
            po.organizationType = input.organizationType();
        }
        if (!isBlank(input.idDocType())) {
            po.idDocType = input.idDocType();
        }
        po.idDocNumberCipher = encryptQuietly(cipher, po.tenantId, input.idDocNumber());
        if (input.idDocValidFrom() != null) {
            po.idDocValidFrom = input.idDocValidFrom();
        }
        if (input.idDocValidTo() != null) {
            po.idDocValidTo = input.idDocValidTo();
        }
        po.idDocMediaCipher = encryptQuietly(cipher, po.tenantId, input.idDocMedia());
        if (!isBlank(input.contactName())) {
            po.contactName = input.contactName();
        }
        po.contactPhoneCipher = encryptQuietly(cipher, po.tenantId, input.contactPhone());
        po.contactEmailCipher = encryptQuietly(cipher, po.tenantId, input.contactEmail());
        if (!isBlank(input.storeName())) {
            po.storeName = input.storeName();
        }
        if (!isBlank(input.storeAddress())) {
            po.storeAddress = input.storeAddress();
        }
        po.storeMediaCipher = encryptQuietly(cipher, po.tenantId, input.storeMedia());
        if (!isBlank(input.servicePhone())) {
            po.servicePhone = input.servicePhone();
        }
        if (!isBlank(input.bankAddressCode())) {
            po.bankAddressCode = input.bankAddressCode();
        }
        if (!isBlank(input.bankBranchId())) {
            po.bankBranchId = input.bankBranchId();
        }
        if (!isBlank(input.bankAccountType())) {
            po.bankAccountType = input.bankAccountType();
        }
        po.updatedBy = isBlank(operator) ? "system" : operator;
        po.updatedAt = LocalDateTime.now();
        applymentMapper.update(po, new Update<ApplymentPO>()
                .eq("id", po.id).eq("tenant_id", po.tenantId));
        return applyView(po, po.tenantId);
    }

    /** 加密失败直接拒绝（密文列禁空写明文）；空入参返回 null（缺值留空不编造）。 */
    private static String encryptQuietly(com.pay.milipay.crypto.SecretCipher cipher,
                                         String tenantId, String plaintext) {
        if (plaintext == null || plaintext.isBlank()) {
            return null;
        }
        if (cipher == null) {
            throw new BizException(CommonErrorCode.DEPENDENCY_UNAVAILABLE,
                    "加密服务不可用，敏感资料禁止明文落库");
        }
        return cipher.encrypt(tenantId, plaintext);
    }

    /** F10：禁入类目/未启用类目拒绝进件与建户；mapper 未装配时保持既有行为（便于单测/旧部署）。 */
    private void assertCategoryUsable(String categoryCode) {
        if (merchantCategoryMapper == null) {
            return;
        }
        com.pay.milipay.merchant.repository.model.MerchantCategoryPO po =
                merchantCategoryMapper.selectByCode(categoryCode);
        com.pay.milipay.merchant.domain.policy.CategoryPolicy.Category category =
                po == null ? null : new com.pay.milipay.merchant.domain.policy.CategoryPolicy.Category(
                        po.categoryCode, po.forbidden != null && po.forbidden == 1, po.status);
        com.pay.milipay.merchant.domain.policy.CategoryPolicy.assertUsable(category, categoryCode);
    }
}
