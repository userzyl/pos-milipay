package com.pay.milipay.recon.service.impl;

import com.pay.milipay.recon.repository.Query;
import com.pay.milipay.recon.service.*;
import com.pay.milipay.common.error.BizException;
import com.pay.milipay.common.error.CommonErrorCode;
import com.pay.milipay.recon.repository.model.ReconBatchPO;
import com.pay.milipay.recon.repository.model.ReconDetailPO;
import com.pay.milipay.recon.repository.model.ReconDiffPO;
import com.pay.milipay.recon.repository.model.ReconSummaryPO;
import com.pay.milipay.recon.repository.ReconBatchRepository;
import com.pay.milipay.recon.repository.ReconDetailRepository;
import com.pay.milipay.recon.repository.ReconDiffRepository;
import com.pay.milipay.recon.repository.ReconSummaryRepository;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * 对账引擎（P2-11 核心）：单边/金额/手续费/状态差异识别，三轮只新增批次，
 * 24h 后自动终态只落“忽略/登记”，不原地重跑、不直接改交易或结算。
 */
@Service
@ConditionalOnProperty(prefix = "pay.recon", name = "enabled", havingValue = "true")
public class ReconServiceImpl implements ReconService {

    private static final Logger log = LoggerFactory.getLogger(ReconServiceImpl.class);

    private final ReconBatchRepository batchMapper;
    private final ReconDetailRepository detailMapper;
    private final ReconSummaryRepository summaryMapper;
    private final ReconDiffRepository diffMapper;
    private final TransactionTemplate transactionTemplate;
    private final org.springframework.beans.factory.ObjectProvider<com.pay.milipay.contracts.config.PlatformConfigApi>
            configApiProvider;
    private final org.springframework.beans.factory.ObjectProvider<com.pay.milipay.contracts.govern.DualConfirmationApi>
            dualConfirmationProvider;

    public ReconServiceImpl(ReconBatchRepository batchMapper, ReconDetailRepository detailMapper,
                        ReconSummaryRepository summaryMapper, ReconDiffRepository diffMapper,
                        TransactionTemplate transactionTemplate) {
        this(batchMapper, detailMapper, summaryMapper, diffMapper, transactionTemplate, null, null);
    }

    @org.springframework.beans.factory.annotation.Autowired
    public ReconServiceImpl(ReconBatchRepository batchMapper, ReconDetailRepository detailMapper,
                        ReconSummaryRepository summaryMapper, ReconDiffRepository diffMapper,
                        TransactionTemplate transactionTemplate,
                        org.springframework.beans.factory.ObjectProvider<com.pay.milipay.contracts.config.PlatformConfigApi>
                                configApiProvider,
                        org.springframework.beans.factory.ObjectProvider<com.pay.milipay.contracts.govern.DualConfirmationApi>
                                dualConfirmationProvider) {
        this.batchMapper = batchMapper;
        this.detailMapper = detailMapper;
        this.summaryMapper = summaryMapper;
        this.diffMapper = diffMapper;
        this.transactionTemplate = transactionTemplate;
        this.configApiProvider = configApiProvider;
        this.dualConfirmationProvider = dualConfirmationProvider;
    }

    public ReconBatchPO start(StartCommand command) {
        if (command == null || command.channelCode() == null || command.settleDate() == null
                || command.roundNo() < 1 || command.roundNo() > 3) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        ReconBatchPO po = new ReconBatchPO();
        po.batchNo = "RB" + System.currentTimeMillis() + UUID.randomUUID().toString().substring(0, 4);
        po.channelCode = command.channelCode();
        po.settleDate = command.settleDate();
        po.roundNo = command.roundNo();
        po.fileRef = command.fileRef();
        po.status = "INIT";
        po.operator = command.operator() == null ? "SYSTEM" : command.operator();
        po.startedAt = LocalDateTime.now();
        po.matchedCnt = 0;
        po.diffCnt = 0;
        po.platformOnlyCnt = 0;
        po.channelOnlyCnt = 0;
        batchMapper.insert(po);
        return po;
    }

    /** 重复批次不原地重跑，调用方应新建下一轮。 */
    public ReconBatchPO nextRound(String batchNo) {
        ReconBatchPO old = batchMapper.selectOne(new Query<ReconBatchPO>()
                .eq("batch_no", batchNo).last("LIMIT 1"));
        if (old == null) {
            throw new BizException(CommonErrorCode.RESOURCE_NOT_FOUND);
        }
        if (old.roundNo >= 3) {
            throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION, "已到第三轮，不能再追平");
        }
        return start(new StartCommand(old.channelCode, old.settleDate, old.roundNo + 1,
                old.fileRef, "SYSTEM"));
    }

    public ReconBatchPO reconcile(ReconcileCommand command) {
        ReconBatchPO batch = batchMapper.selectOne(new Query<ReconBatchPO>()
                .eq("batch_no", command.batchNo()).last("LIMIT 1"));
        if (batch == null) {
            throw new BizException(CommonErrorCode.RESOURCE_NOT_FOUND);
        }
        // P1-5：批次一旦生成即冻结；只有 INIT 可首次执行，重复调用不得重复落明细/差异。
        if (!"INIT".equals(batch.status)) {
            throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION,
                    "批次已执行，禁止重复对账: " + batch.status);
        }
        // P1-3：渠道行必须已回填租户/商户；缺失时显式拒绝，绝不让 NOT NULL 直接炸库。
        assertAttributed(command.platform(), "平台");
        assertAttributed(command.channel(), "渠道");
        Map<String, Line> platform = index(command.platform());
        Map<String, Line> channel = index(command.channel());
        List<ReconDetailPO> details = new ArrayList<>();
        List<ReconDiffPO> diffs = new ArrayList<>();
        int matched = 0;
        int platformOnly = 0;
        int channelOnly = 0;

        for (Map.Entry<String, Line> e : platform.entrySet()) {
            Line p = e.getValue();
            Line c = channel.get(e.getKey());
            if (c == null) {
                details.add(detail(batch, p, null, "DIFF", "PLATFORM_ONLY"));
                diffs.add(diff(batch, p, null, "PLATFORM_ONLY", p.amount()));
                platformOnly++;
                continue;
            }
            String diffType = classify(p, c);
            if (diffType == null) {
                details.add(detail(batch, p, c, "MATCHED", null));
                matched++;
            } else {
                details.add(detail(batch, p, c, "DIFF", diffType));
                diffs.add(diff(batch, p, c, diffType, p.amount() - c.amount()));
            }
        }
        for (Map.Entry<String, Line> e : channel.entrySet()) {
            if (!platform.containsKey(e.getKey())) {
                details.add(detail(batch, null, e.getValue(), "DIFF", "CHANNEL_ONLY"));
                diffs.add(diff(batch, null, e.getValue(), "CHANNEL_ONLY", -e.getValue().amount()));
                channelOnly++;
            }
        }
        // 重复入账：同侧同键出现多次必须报 DUPLICATE，不得静默丢（13 §6.3 八类之一）
        for (Line dup : duplicates(command.platform())) {
            details.add(detail(batch, dup, null, "DIFF", "DUPLICATE"));
            diffs.add(diff(batch, dup, null, "DUPLICATE", 0));
            platformOnly++;
        }
        for (Line dup : duplicates(command.channel())) {
            details.add(detail(batch, null, dup, "DIFF", "DUPLICATE"));
            diffs.add(diff(batch, null, dup, "DUPLICATE", 0));
            channelOnly++;
        }
        long platformAmount = command.platform().stream().mapToLong(Line::amount).sum();
        long channelAmount = command.channel().stream().mapToLong(Line::amount).sum();

        int finalMatched = matched;
        int finalPlatformOnly = platformOnly;
        int finalChannelOnly = channelOnly;
        transactionTemplate.executeWithoutResult(status -> {
            details.forEach(detailMapper::insert);
            diffs.forEach(diffMapper::insert);
            // 汇总按商户聚合；合计不平但明细齐全也单独记 SUMMARY_DIFF
            Map<String, long[]> byMch = new LinkedHashMap<>();
            Map<String, String> tenantByMch = new LinkedHashMap<>();
            command.platform().forEach(l -> {
                byMch.computeIfAbsent(l.mchNo(), k -> new long[4])[0]++;
                tenantByMch.putIfAbsent(l.mchNo(), l.tenantId());
            });
            command.platform().forEach(l -> byMch.get(l.mchNo())[1] += l.amount());
            command.channel().forEach(l -> {
                byMch.computeIfAbsent(l.mchNo(), k -> new long[4])[2]++;
                tenantByMch.putIfAbsent(l.mchNo(), l.tenantId());
            });
            command.channel().forEach(l -> byMch.get(l.mchNo())[3] += l.amount());
            byMch.forEach((mch, v) -> {
                ReconSummaryPO s = new ReconSummaryPO();
                s.summaryNo = "RS" + System.currentTimeMillis() + UUID.randomUUID().toString().substring(0, 4);
                s.batchNo = batch.batchNo;
                // 汇总租户必须取商户归属，不能取批次操作人（F-09）
                s.tenantId = tenantByMch.getOrDefault(mch, batch.operator);
                s.mchNo = mch;
                s.platformCnt = (int) v[0];
                s.platformAmount = v[1];
                s.channelCnt = (int) v[2];
                s.channelAmount = v[3];
                s.delta = v[1] - v[3];
                s.balanced = s.delta == 0 ? 1 : 0;
                summaryMapper.insert(s);
            });
            batch.matchedCnt = finalMatched;
            batch.diffCnt = diffs.size();
            batch.platformOnlyCnt = finalPlatformOnly;
            batch.channelOnlyCnt = finalChannelOnly;
            batch.platformCnt = command.platform().size();
            batch.platformAmount = platformAmount;
            batch.fileRows = command.channel().size();
            batch.fileAmount = channelAmount;
            batch.status = diffs.isEmpty() ? "MATCHED" : "DIFF_PENDING";
            batch.finishedAt = LocalDateTime.now();
            batchMapper.updateById(batch);
        });
        return batch;
    }

    /**
     * FIN-03（§11.3）：差异五动作。
     *
     * <p><b>双人复核适用于全部五个动作，不只补单/销账。</b>
     * 原实现只对 SUPPLEMENT/WRITE_OFF 校验，导致 IGNORE（抹掉一笔差异）、
     * TRANSFER_MANUAL（把差异甩给人工池）、HOLD（挂账）都能单人完成——
     * 这三类同样是"钱去哪了"的决定，必须双人。</p>
     *
     * <p>阈值 1000 元（100000 分）按差异金额判定；低于阈值单人可处置但同样留痕。
     * 动作只改差异处置状态，不直接改交易或结算金额。</p>
     */
    public ReconDiffPO handle(ReconService.HandleCommand command) {
        if (command == null || command.diffNo() == null || command.action() == null) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        String action = command.action().toUpperCase(java.util.Locale.ROOT);
        if (!java.util.Set.of("SUPPLEMENT", "HOLD", "WRITE_OFF", "IGNORE", "TRANSFER_MANUAL")
                .contains(action)) {
            throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION, "不支持的差异动作: " + action);
        }
        ReconDiffPO diff = diffMapper.selectOne(new Query<ReconDiffPO>()
                .eq("diff_no", command.diffNo()).last("LIMIT 1"));
        if (diff == null) {
            throw new BizException(CommonErrorCode.RESOURCE_NOT_FOUND);
        }
        if (!"OPEN".equals(diff.status) && !"HANDLING".equals(diff.status)) {
            throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION,
                    "差异已终态，禁止处置: " + diff.status);
        }
        if (command.reasonCode() == null || command.reasonCode().isBlank()) {
            throw new BizException(CommonErrorCode.PARAM_MISSING, "差异处置必须填写原因码");
        }
        boolean amountChanging = "SUPPLEMENT".equals(action) || "WRITE_OFF".equals(action);
        if (amountChanging && (command.evidenceRef() == null || command.evidenceRef().isBlank())) {
            throw new BizException(CommonErrorCode.PARAM_MISSING, "补单/销账必须提供证据引用");
        }
        // S08 / §11.3：五动作各自必填项（缺项显式拒绝，不静默放行）。
        // 顺序：先做动作级校验（含"涉金额禁止 IGNORE"），再进入双人复核——被禁止的动作不应先发起确认单。
        switch (action) {
            case "HOLD" -> {
                if (command.holdExpectAt() == null) {
                    throw new BizException(CommonErrorCode.PARAM_MISSING, "挂账必须填写预计处理时间");
                }
            }
            case "WRITE_OFF" -> {
                String owner = command.writeoffOwner();
                if (owner == null || owner.isBlank()
                        || !java.util.Set.of("PLATFORM", "CHANNEL", "MERCHANT").contains(owner.toUpperCase(java.util.Locale.ROOT))) {
                    throw new BizException(CommonErrorCode.PARAM_MISSING,
                            "销账必须填写责任方（PLATFORM/CHANNEL/MERCHANT）");
                }
            }
            case "IGNORE" -> {
                String reason = command.ignoreReason();
                if (reason == null || reason.isBlank()
                        || !java.util.Set.of("ALREADY_IGNORED", "AMOUNT_MISMATCH", "DUPLICATE_POSTING")
                        .contains(reason.toUpperCase(java.util.Locale.ROOT))) {
                    throw new BizException(CommonErrorCode.PARAM_MISSING,
                            "忽略必须填写固定理由（ALREADY_IGNORED/AMOUNT_MISMATCH/DUPLICATE_POSTING）");
                }
                // §11.3：涉及金额的差异不得 IGNORE（抹掉一笔钱必须补单/销账/转人工）。
                if (diff.delta != null && diff.delta != 0L) {
                    throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION,
                            "涉及金额的差异禁止忽略，请走补单/销账/转人工");
                }
            }
            case "TRANSFER_MANUAL" -> {
                if (command.manualTicketNo() == null || command.manualTicketNo().isBlank()
                        || command.manualOwner() == null || command.manualOwner().isBlank()) {
                    throw new BizException(CommonErrorCode.PARAM_MISSING,
                            "转人工必须填写工单号与归属人");
                }
            }
            default -> {
            }
        }
        if (requiresDualReview(diff)) {
            com.pay.milipay.contracts.govern.DualConfirmationApi api = dualConfirmationProvider == null
                    ? null : dualConfirmationProvider.getIfAvailable();
            if (api == null) {
                throw new BizException(CommonErrorCode.DEPENDENCY_UNAVAILABLE,
                        "双人确认服务未装配，禁止处置需复核差异");
            }
            api.assertConfirmed("RECON_DIFF_HANDLE", command.diffNo(),
                    command.confirmationId(), command.handler());
        }
        String beforeJson = snapshotJson(diff);
        diff.action = action;
        diff.reasonCode = command.reasonCode();
        diff.evidenceRef = command.evidenceRef();
        diff.handler = command.handler();
        diff.handledAt = LocalDateTime.now();
        diff.holdExpectAt = command.holdExpectAt();
        diff.writeoffOwner = command.writeoffOwner() == null ? null
                : command.writeoffOwner().toUpperCase(java.util.Locale.ROOT);
        diff.ignoreReason = command.ignoreReason() == null ? null
                : command.ignoreReason().toUpperCase(java.util.Locale.ROOT);
        diff.manualTicketNo = command.manualTicketNo();
        diff.manualOwner = command.manualOwner();
        switch (action) {
            case "SUPPLEMENT" -> {
                diff.status = "RESOLVED";
                diff.resolution = "SUPPLEMENT";
            }
            case "HOLD" -> {
                diff.status = "HANDLING";
                diff.poolType = "HOLDING";
            }
            case "WRITE_OFF" -> {
                diff.status = "CLOSED";
                diff.resolution = "WRITE_OFF";
                diff.closedAt = LocalDateTime.now();
            }
            case "IGNORE" -> {
                diff.status = "RESOLVED";
                diff.resolution = "IGNORED";
            }
            default -> {
                diff.status = "OPEN";
                diff.poolType = "TO_MANUAL";
            }
        }
        diff.afterJson = snapshotJson(diff);
        diff.beforeJson = beforeJson;
        // S08：补单/状态不符/重复入账类差异处置后仍需查单收敛确认（联动标记留痕）。
        if (diff.diffType != null && java.util.Set.of("PLATFORM_ONLY", "CHANNEL_ONLY", "DUPLICATE",
                "AMOUNT_DIFF", "SHORT_DIFF", "LONG_DIFF", "STATUS_DIFF").contains(diff.diffType)) {
            diff.linkageFlag = diff.linkageFlag == null ? 1 : diff.linkageFlag;
            diff.linkageDetail = diff.linkageDetail == null
                    ? "PENDING_QUERY_CONVERGE" : diff.linkageDetail;
        }
        diffMapper.updateById(diff);
        return diff;
    }

    /** S08：处置前后快照（最小 JSON，字段口径与 recon_diff 对齐；避免引入 Jackson 依赖）。 */
    private static String snapshotJson(ReconDiffPO d) {
        return "{\"status\":\"" + nullToEmpty(d.status) + "\",\"action\":\"" + nullToEmpty(d.action)
                + "\",\"resolution\":\"" + nullToEmpty(d.resolution) + "\",\"poolType\":\""
                + nullToEmpty(d.poolType) + "\",\"delta\":" + (d.delta == null ? 0L : d.delta)
                + ",\"handler\":\"" + nullToEmpty(d.handler) + "\"}";
    }

    private static String nullToEmpty(String v) {
        return v == null ? "" : v.replace("\"", "'");
    }

    /**
     * F01：是否需要双人复核。金额只认差异单差额（不接受请求体金额），
     * 阈值默认 100000 分（1000 元），可由 sys_config 租户覆盖。
     */
    private boolean requiresDualReview(ReconDiffPO diff) {
        return diffAmountForReview(diff) >= thresholdFen(diff.tenantId);
    }

    private static long diffAmountForReview(ReconDiffPO diff) {
        return diff.delta != null ? Math.abs(diff.delta) : Math.abs(diffAmount(diff));
    }

    private long thresholdFen(String tenantId) {
        com.pay.milipay.contracts.config.PlatformConfigApi api = configApiProvider == null
                ? null : configApiProvider.getIfAvailable();
        if (api == null) {
            return 100_000L;
        }
        return api.valueAsLong("recon.dual_review_threshold_fen", tenantId).orElse(100_000L);
    }

    @Override
    public ReconService.PrepareView prepare(ReconService.PrepareCommand command) {
        if (command == null || command.diffNo() == null || command.diffNo().isBlank()) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        ReconDiffPO diff = diffMapper.selectOne(new Query<ReconDiffPO>()
                .eq("diff_no", command.diffNo()).last("LIMIT 1"));
        if (diff == null) {
            throw new BizException(CommonErrorCode.RESOURCE_NOT_FOUND);
        }
        long amount = diffAmountForReview(diff);
        long threshold = thresholdFen(diff.tenantId);
        if (amount < threshold) {
            return new ReconService.PrepareView(false, null, amount, threshold);
        }
        com.pay.milipay.contracts.govern.DualConfirmationApi api = dualConfirmationProvider == null
                ? null : dualConfirmationProvider.getIfAvailable();
        if (api == null) {
            throw new BizException(CommonErrorCode.DEPENDENCY_UNAVAILABLE,
                    "双人确认服务未装配，禁止处置需复核差异");
        }
        Long id = api.initiate("RECON_DIFF_HANDLE", command.diffNo(), command.handler(),
                "对账差异处置 " + command.diffNo() + "，差额 " + amount + " 分");
        return new ReconService.PrepareView(true, id, amount, threshold);
    }

    /** 差异金额：平台金额与渠道金额之差的绝对值；两者皆空按 0。 */
    private static long diffAmount(ReconDiffPO diff) {
        long platform = diff.platformAmount == null ? 0L : diff.platformAmount;
        long channel = diff.channelAmount == null ? 0L : diff.channelAmount;
        return platform - channel;
    }

    /**
     * 24h 自动终态：只把超期 OPEN 差异落 RESOLVED + IGNORED，不修改交易或结算。
     * 写 auto_ignored / ignore_reason_code（AUTO_TIMEOUT），返回只计实际关闭项；
     * owner 为空的差异不静默跳过，转入 TO_MANUAL 并告警。
     */
    public int autoCloseExpired(LocalDateTime now) {
        List<ReconDiffPO> expired = diffMapper.selectList(new Query<ReconDiffPO>()
                .eq("status", "OPEN").lt("deadline_at", now));
        int closed = 0;
        for (ReconDiffPO diff : expired) {
            // 18T §4/§6：owner 为空不得关闭；24h 只到 RESOLVED + IGNORED，禁直接 CLOSED
            if (diff.owner == null || diff.owner.isBlank()) {
                log.warn("recon diff owner missing, move to manual diffNo={} tenant={}",
                        diff.diffNo, diff.tenantId);
                diff.poolType = "TO_MANUAL";
                diffMapper.updateById(diff);
                continue;
            }
            diff.status = "RESOLVED";
            diff.resolution = "IGNORED";
            diff.action = "IGNORE";
            diff.autoIgnored = 1;
            diff.ignoreReasonCode = "AUTO_TIMEOUT";
            diff.handledAt = now;
            diffMapper.updateById(diff);
            closed++;
        }
        return closed;
    }

    /**
     * §11.1 汇总级（按月）：按渠道 × 月聚合日批次汇总。
     *
     * <p>只读聚合，不写入新对账结果；返回按月 × 商户的汇总（笔数/金额/差额/是否平）。
     * 汇总相等不代表无差异——两笔反向错账可在汇总上抵消，明细级仍必须跑。</p>
     */
    @Override
    public List<MonthlySummary> monthlySummary(String tenantId, String channelCode,
                                               java.time.YearMonth month) {
        if (tenantId == null || tenantId.isBlank() || month == null) {
            throw new BizException(CommonErrorCode.PARAM_MISSING, "按月汇总必须指定租户与月份");
        }
        java.time.LocalDate start = month.atDay(1);
        java.time.LocalDate end = month.atEndOfMonth();
        Query<ReconBatchPO> batchQuery = new Query<ReconBatchPO>()
                .ge("settle_date", start).le("settle_date", end);
        if (channelCode != null && !channelCode.isBlank()) {
            batchQuery.eq("channel_code", channelCode);
        }
        List<String> batchNos = batchMapper.selectList(batchQuery).stream()
                .map(b -> b.batchNo).filter(java.util.Objects::nonNull).toList();
        if (batchNos.isEmpty()) {
            return List.of();
        }
        List<ReconSummaryPO> summaries = summaryMapper.selectList(new Query<ReconSummaryPO>()
                .in("batch_no", batchNos));
        Map<String, ReconSummaryPO> byMch = new LinkedHashMap<>();
        for (ReconSummaryPO s : summaries) {
            if (!tenantId.equals(s.tenantId)) {
                continue;
            }
            String key = s.mchNo == null ? "" : s.mchNo;
            ReconSummaryPO agg = byMch.computeIfAbsent(key, k -> {
                ReconSummaryPO po = new ReconSummaryPO();
                po.summaryNo = "RSUM" + month.format(
                        java.time.format.DateTimeFormatter.ofPattern("yyyyMM"));
                po.batchNo = "MONTH:" + po.summaryNo;
                po.tenantId = tenantId;
                po.mchNo = s.mchNo;
                po.platformCnt = 0;
                po.platformAmount = 0L;
                po.channelCnt = 0;
                po.channelAmount = 0L;
                po.delta = 0L;
                po.balanced = 1;
                return po;
            });
            agg.platformCnt += s.platformCnt == null ? 0 : s.platformCnt;
            agg.platformAmount += s.platformAmount == null ? 0L : s.platformAmount;
            agg.channelCnt += s.channelCnt == null ? 0 : s.channelCnt;
            agg.channelAmount += s.channelAmount == null ? 0L : s.channelAmount;
        }
        byMch.values().forEach(agg -> {
            agg.delta = agg.platformAmount - agg.channelAmount;
            agg.balanced = agg.delta == 0L ? 1 : 0;
        });
        return byMch.values().stream()
                .map(agg -> new MonthlySummary(agg.mchNo,
                        agg.platformCnt == null ? 0 : agg.platformCnt,
                        agg.platformAmount == null ? 0L : agg.platformAmount,
                        agg.channelCnt == null ? 0 : agg.channelCnt,
                        agg.channelAmount == null ? 0L : agg.channelAmount,
                        agg.delta == null ? 0L : agg.delta,
                        agg.balanced != null && agg.balanced == 1))
                .toList();
    }

    /** 差异“已登记”出口：仅 OPEN/HANDLING 可登记；不改金额、不关闭差异。 */
    @Override
    public ReconDiffPO register(String tenantId, String diffNo, String reasonCode, String handler) {
        if (diffNo == null || diffNo.isBlank()) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        ReconDiffPO diff = diffMapper.selectOne(new Query<ReconDiffPO>()
                .eq("diff_no", diffNo).last("LIMIT 1"));
        if (diff == null) {
            throw new BizException(CommonErrorCode.RESOURCE_NOT_FOUND);
        }
        if (tenantId != null && !tenantId.isBlank() && !tenantId.equals(diff.tenantId)) {
            throw new BizException(CommonErrorCode.RESOURCE_NOT_FOUND);
        }
        if (!"OPEN".equals(diff.status) && !"HANDLING".equals(diff.status)) {
            throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION,
                    "差异已终态，不能登记: " + diff.status);
        }
        diff.status = "RESOLVED";
        diff.resolution = "REGISTERED";
        diff.reasonCode = reasonCode == null || reasonCode.isBlank() ? "REGISTERED" : reasonCode;
        diff.handler = handler;
        diff.handledAt = LocalDateTime.now();
        diffMapper.updateById(diff);
        return diff;
    }

    /**
     * 归并键（S08 加固）：优先 out_trade_no（重付场景同一业务单多 pay_no 归并到一行），
     * 其次 pay_no，最后 channel_trade_no。
     */
    private static String mergeKey(Line line) {
        if (line.outTradeNo() != null && !line.outTradeNo().isBlank()) {
            return line.outTradeNo();
        }
        return line.payNo() != null ? line.payNo() : line.channelTradeNo();
    }

    /** 同侧重复键（归并键重复）必须单独报 DUPLICATE。 */
    private List<Line> duplicates(List<Line> lines) {
        Map<String, Integer> seen = new LinkedHashMap<>();
        List<Line> dups = new ArrayList<>();
        for (Line line : lines) {
            String key = mergeKey(line);
            if (key == null) {
                continue;
            }
            if (seen.merge(key, 1, Integer::sum) == 2) {
                dups.add(line);
            }
        }
        return dups;
    }

    private Map<String, Line> index(List<Line> lines) {
        Map<String, Line> map = new LinkedHashMap<>();
        for (Line line : lines) {
            String key = mergeKey(line);
            if (key == null) {
                continue;
            }
            if (map.putIfAbsent(key, line) != null) {
                // 重复键不覆盖，保留首条；差异由 channel/duplicate 检查表达
                continue;
            }
        }
        return map;
    }

    private String classify(Line p, Line c) {
        boolean statusDiff = p.status() != null && c.status() != null
                && !p.status().equals(c.status());
        if (p.amount() != c.amount()) {
            // 13 §6.3 八类：只有金额不等 → 按方向拆长款/短款；金额与状态同时不符 → 通用“金额不符”。
            if (statusDiff) {
                return "AMOUNT_DIFF";
            }
            return p.amount() > c.amount() ? "SHORT_DIFF" : "LONG_DIFF";
        }
        if (p.fee() != c.fee()) {
            return "FEE_DIFF";
        }
        if (p.status() != null && c.status() != null && !p.status().equals(c.status())) {
            return "STATUS_DIFF";
        }
        return null;
    }

    private ReconDetailPO detail(ReconBatchPO batch, Line p, Line c, String result, String diffType) {
        ReconDetailPO d = new ReconDetailPO();
        d.detailNo = "RD" + System.currentTimeMillis() + UUID.randomUUID().toString().substring(0, 4);
        d.batchNo = batch.batchNo;
        d.roundNo = batch.roundNo;
        d.tenantId = (p != null ? p.tenantId() : c.tenantId());
        d.payNo = p == null ? null : p.payNo();
        d.channelTradeNo = c == null ? (p == null ? null : p.channelTradeNo()) : c.channelTradeNo();
        // N3-P2-6：channel-only 行 pay_no 为空，用 channel_trade_no 作为非空幂等键。
        // 重复入账单独占一条 detail：用 detailNo 做唯一后缀，避免与首条同键触发 1062。
        d.dedupKey = "DUPLICATE".equals(diffType) ? d.detailNo
                : (d.payNo != null ? d.payNo
                : (d.channelTradeNo != null ? d.channelTradeNo : d.detailNo));
        d.platformAmount = p == null ? null : p.amount();
        d.channelAmount = c == null ? null : c.amount();
        d.platformFee = p == null ? null : p.fee();
        d.channelFee = c == null ? null : c.fee();
        d.platformStatus = p == null ? null : p.status();
        d.channelStatus = c == null ? null : c.status();
        d.matchResult = result;
        d.diffType = diffType;
        d.settleDate = batch.settleDate;
        return d;
    }

    private ReconDiffPO diff(ReconBatchPO batch, Line p, Line c, String type, long delta) {
        ReconDiffPO d = new ReconDiffPO();
        d.diffNo = "DF" + System.currentTimeMillis() + UUID.randomUUID().toString().substring(0, 4);
        d.tenantId = p != null ? p.tenantId() : c.tenantId();
        d.batchNo = batch.batchNo;
        d.roundNo = batch.roundNo;
        d.diffType = type;
        d.payNo = p == null ? null : p.payNo();
        d.channelTradeNo = c == null ? null : c.channelTradeNo();
        d.platformAmount = p == null ? null : p.amount();
        d.channelAmount = c == null ? null : c.amount();
        d.delta = delta;
        // P1-4：owner 生成时即确定（商户优先，其次租户），保证 24h 自动终态可执行。
        String mch = p != null ? p.mchNo() : c.mchNo();
        String tenant = p != null ? p.tenantId() : c.tenantId();
        d.owner = mch != null && !mch.isBlank() ? mch : tenant;
        d.deadlineAt = LocalDateTime.now().plusHours(24);
        d.poolType = "PENDING";
        d.status = "OPEN";
        // S08：补单/状态不符/重复入账类差异生成即标记"待查单收敛"（联动既有 T-18/T-22 查单任务）。
        if (java.util.Set.of("PLATFORM_ONLY", "CHANNEL_ONLY", "DUPLICATE", "AMOUNT_DIFF",
                "SHORT_DIFF", "LONG_DIFF", "STATUS_DIFF").contains(type)) {
            d.linkageFlag = 1;
            d.linkageDetail = "PENDING_QUERY_CONVERGE";
        }
        return d;
    }

    /** P1-3：渠道/平台行必须能确定租户；缺失时显式报错并列出单号，避免落库 NOT NULL 失败。 */
    private void assertAttributed(List<Line> lines, String side) {
        List<String> missing = new ArrayList<>();
        for (Line line : lines) {
            boolean noTenant = line.tenantId() == null || line.tenantId().isBlank();
            boolean noMch = line.mchNo() == null || line.mchNo().isBlank();
            if (noTenant || noMch) {
                missing.add((line.payNo() != null ? line.payNo() : line.channelTradeNo())
                        + (noTenant ? "[tenant]" : "") + (noMch ? "[mch]" : ""));
            }
        }
        if (!missing.isEmpty()) {
            throw new BizException(CommonErrorCode.RESOURCE_NOT_FOUND,
                    side + "账单行无法回填租户/商户，请先补单: " + String.join(",", missing));
        }
    }
}
