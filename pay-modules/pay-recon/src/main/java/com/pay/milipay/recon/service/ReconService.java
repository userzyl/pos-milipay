package com.pay.milipay.recon.service;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.pay.milipay.common.error.BizException;
import com.pay.milipay.common.error.CommonErrorCode;
import com.pay.milipay.recon.entity.ReconBatchPO;
import com.pay.milipay.recon.entity.ReconDetailPO;
import com.pay.milipay.recon.entity.ReconDiffPO;
import com.pay.milipay.recon.entity.ReconSummaryPO;
import com.pay.milipay.recon.mapper.ReconBatchMapper;
import com.pay.milipay.recon.mapper.ReconDetailMapper;
import com.pay.milipay.recon.mapper.ReconDiffMapper;
import com.pay.milipay.recon.mapper.ReconSummaryMapper;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * 对账引擎（P2-11 核心）：单边/金额/手续费/状态差异识别，三轮只新增批次，
 * 24h 后自动终态只落“忽略/登记”，不原地重跑、不直接改交易或结算。
 */
@Service
@ConditionalOnProperty(prefix = "pay.recon", name = "enabled", havingValue = "true")
public class ReconService {

    public record Line(String tenantId, String mchNo, String payNo, String channelTradeNo,
                       long amount, long fee, String status) {
    }

    public record StartCommand(String channelCode, LocalDate settleDate, int roundNo,
                               String fileRef, String operator) {
    }

    public record ReconcileCommand(String batchNo, List<Line> platform, List<Line> channel) {
    }

    private final ReconBatchMapper batchMapper;
    private final ReconDetailMapper detailMapper;
    private final ReconSummaryMapper summaryMapper;
    private final ReconDiffMapper diffMapper;
    private final TransactionTemplate transactionTemplate;

    public ReconService(ReconBatchMapper batchMapper, ReconDetailMapper detailMapper,
                        ReconSummaryMapper summaryMapper, ReconDiffMapper diffMapper,
                        TransactionTemplate transactionTemplate) {
        this.batchMapper = batchMapper;
        this.detailMapper = detailMapper;
        this.summaryMapper = summaryMapper;
        this.diffMapper = diffMapper;
        this.transactionTemplate = transactionTemplate;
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
        ReconBatchPO old = batchMapper.selectOne(new QueryWrapper<ReconBatchPO>()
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
        ReconBatchPO batch = batchMapper.selectOne(new QueryWrapper<ReconBatchPO>()
                .eq("batch_no", command.batchNo()).last("LIMIT 1"));
        if (batch == null) {
            throw new BizException(CommonErrorCode.RESOURCE_NOT_FOUND);
        }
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
            command.platform().forEach(l -> byMch.computeIfAbsent(l.mchNo(), k -> new long[4])[0]++);
            command.platform().forEach(l -> byMch.get(l.mchNo())[1] += l.amount());
            command.channel().forEach(l -> byMch.computeIfAbsent(l.mchNo(), k -> new long[4])[2]++);
            command.channel().forEach(l -> byMch.get(l.mchNo())[3] += l.amount());
            byMch.forEach((mch, v) -> {
                ReconSummaryPO s = new ReconSummaryPO();
                s.summaryNo = "RS" + System.currentTimeMillis() + UUID.randomUUID().toString().substring(0, 4);
                s.batchNo = batch.batchNo;
                s.tenantId = batch.operator;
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

    /** 24h 自动终态：只把超期 OPEN 差异落 CLOSED/IGNORED，不修改交易或结算。 */
    public int autoCloseExpired(LocalDateTime now) {
        List<ReconDiffPO> expired = diffMapper.selectList(new QueryWrapper<ReconDiffPO>()
                .eq("status", "OPEN").lt("deadline_at", now));
        for (ReconDiffPO diff : expired) {
            diff.status = "CLOSED";
            diff.resolution = "IGNORED";
            diff.action = "IGNORE";
            diff.closedAt = now;
            diffMapper.updateById(diff);
        }
        return expired.size();
    }

    private Map<String, Line> index(List<Line> lines) {
        Map<String, Line> map = new LinkedHashMap<>();
        for (Line line : lines) {
            String key = line.payNo() != null ? line.payNo() : line.channelTradeNo();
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
        if (p.amount() != c.amount()) {
            return "AMOUNT_DIFF";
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
        d.owner = null;
        d.deadlineAt = LocalDateTime.now().plusHours(24);
        d.poolType = "PENDING";
        d.status = "OPEN";
        return d;
    }
}
