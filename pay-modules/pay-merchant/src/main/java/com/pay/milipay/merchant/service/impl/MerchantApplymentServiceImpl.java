package com.pay.milipay.merchant.service.impl;

import com.pay.milipay.adapters.spi.AdapterNotReadyException;
import com.pay.milipay.adapters.spi.ChannelAdapter;
import com.pay.milipay.adapters.wxpay.WxApplymentStateMapper;
import com.pay.milipay.contracts.channel.ChannelAdapterProviderApi;
import com.pay.milipay.contracts.channel.ChannelApplymentApi;
import com.pay.milipay.crypto.SecretCipher;
import com.pay.milipay.merchant.mapper.ApplymentMapper;
import com.pay.milipay.merchant.repository.model.ApplymentPO;
import com.pay.milipay.merchant.service.MerchantApplymentService;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * P-D3：渠道进件实现（applyment4sub）。
 *
 * <p>红线 9：平台记"已开通"只能来自渠道回执 {@code FINISHED} 且拿到 {@code sub_mchid}；
 * 驳回明细原样保存，未知状态码停留并告警，不得推断通过。</p>
 */
@Service
@ConditionalOnProperty(prefix = "pay.merchant", name = "enabled", havingValue = "true")
public class MerchantApplymentServiceImpl implements MerchantApplymentService {

    private static final Logger log = LoggerFactory.getLogger(MerchantApplymentServiceImpl.class);
    private static final int POLL_INTERVAL_MINUTES = 10;

    private final ChannelAdapterProviderApi adapterProvider;
    private final ApplymentMapper applymentMapper;
    private final SecretCipher secretCipher;

    /** P-D3 → P-D1：回执开通后自动建台账；未装配时跳过。 */
    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private com.pay.milipay.contracts.channel.ChannelMerchantMappingApi mappingApi;

    /** P-D3 → F14：回执开通后同步回写商户报备状态，关闭"进件成功但仍下不了单"的断链。 */
    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private com.pay.milipay.merchant.mapper.MchProfileMapper mchProfileMapper;

    /** S04 / P-D3 P2：未知状态与一致性巡检告警统一走 AlertApi（治理域落库）。 */
    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private org.springframework.beans.factory.ObjectProvider<
            com.pay.milipay.contracts.govern.AlertApi> alertApiProvider;

    public MerchantApplymentServiceImpl(ChannelAdapterProviderApi adapterProvider,
                                        ApplymentMapper applymentMapper,
                                        SecretCipher secretCipher) {
        this.adapterProvider = adapterProvider;
        this.applymentMapper = applymentMapper;
        this.secretCipher = secretCipher;
    }

    @Override
    public ChannelApplymentApi.ChannelApplymentView submit(String tenantId, String sourceNo,
                                                           String channelCode, String businessCode,
                                                           Map<String, Object> fields,
                                                           Map<String, String> sensitiveFields) {
        ChannelAdapter adapter = resolve(channelCode, sourceNo);
        ChannelAdapter.ApplymentResult result = adapter.submitApplyment(
                new ChannelAdapter.ApplymentCommand(tenantId, sourceNo, channelCode, businessCode,
                        fields, sensitiveFields));
        return view(result);
    }

    @Override
    public ChannelApplymentApi.ChannelApplymentView query(String tenantId, String sourceNo,
                                                          String channelCode, String businessCode,
                                                          String applymentId) {
        ChannelAdapter adapter = resolve(channelCode, sourceNo);
        ChannelAdapter.ApplymentResult result = adapter.queryApplyment(
                new ChannelAdapter.ApplymentQueryCommand(tenantId, sourceNo, channelCode,
                        businessCode, applymentId));
        return view(result);
    }

    @Override
    @Transactional
    public boolean applyReceipt(ApplymentPO po, ChannelApplymentApi.ChannelApplymentView view) {
        if (po == null || view == null) {
            return false;
        }
        LocalDateTime now = LocalDateTime.now();
        po.businessCode = view.businessCode() == null ? po.businessCode : view.businessCode();
        po.channelApplymentId = view.applymentId();
        po.channelApplyState = view.rawState();
        po.channelStateMsg = truncate(view.stateMsg(), 256);
        po.auditDetailJson = view.auditDetailJson();
        po.channelReceiptAt = now;
        // P-D3 P2：REJECTED 时解析 audit_detail 落双层驳回原因
        if (WxApplymentStateMapper.REJECTED.equals(
                WxApplymentStateMapper.toReportStatus(view.rawState()))) {
            parseAuditDetail(po, view.auditDetailJson());
        }        po.pollCnt = (po.pollCnt == null ? 0 : po.pollCnt) + 1;
        po.nextPollAt = now.plusMinutes(POLL_INTERVAL_MINUTES);
        if (view.signUrl() != null && !view.signUrl().isBlank()) {
            po.signUrlCipher = secretCipher.encrypt(po.tenantId, view.signUrl());
        }
        String report = WxApplymentStateMapper.toReportStatus(view.rawState());
        if (WxApplymentStateMapper.unknown(view.rawState())) {
            log.warn("unknown applyment state tenant={} applyNo={} state={}",
                    po.tenantId, po.applyNo, view.rawState());
            po.nextPollAt = now.plusMinutes(5);
            // 未知状态停留，绝不能置开通
            applyNonOpen(po, report, now);
            raiseAlert("APPLYMENT_UNKNOWN_STATE",
                    po.channelCode + "@" + po.applyNo,
                    "进件未知渠道状态: " + view.rawState());
            applymentMapper.updateById(po);
            return false;
        }
        boolean finishedState = view.finished()
                || "APPLYMENT_STATE_FINISHED".equalsIgnoreCase(view.rawState());
        if (finishedState && (view.subMchid() == null || view.subMchid().isBlank())) {
            // W18：FINISHED 但未返回 sub_mchid 仍不可开通（第 8.2 节：否则 NEED_SIGN）
            applyNonOpen(po, WxApplymentStateMapper.NEED_SIGN, now);
            applymentMapper.updateById(po);
            return false;
        }
        if (finishedState && view.subMchid() != null && !view.subMchid().isBlank()) {
            po.step = "ACTIVATED";
            po.reportStatus = "ACTIVE";
            po.approvedAt = now;
            po.nextPollAt = null;
            po.subMchidCipher = secretCipher.encrypt(po.tenantId, view.subMchid());
            applymentMapper.updateById(po);
            registerMapping(po, view);
            writeBackReported(po);
            return true;
        }
        applyNonOpen(po, report, now);
        applymentMapper.updateById(po);
        return false;
    }

    /** 台账建档失败只告警，不回滚已开通的回执；下次巡检可重试。 */
    private void registerMapping(ApplymentPO po, ChannelApplymentApi.ChannelApplymentView view) {
        if (mappingApi == null || po.mchNo == null || po.mchNo.isBlank()) {
            return;
        }
        try {
            mappingApi.registerFromApplyment(po.tenantId, po.mchNo, po.spNo, po.channelCode,
                    po.sourceNo, view.subMchid(), null, view.applymentId(), po.businessCode,
                    java.util.Set.of());
        } catch (RuntimeException e) {
            log.warn("applyment mapping register failed applyNo={} err={}", po.applyNo,
                    e.getMessage());
        }
    }

    /** 回执开通后回写 mch_profile.report_status=REPORTED；失败只告警，不推翻已开通的回执。 */
    private void writeBackReported(ApplymentPO po) {
        if (mchProfileMapper == null || po.mchNo == null || po.mchNo.isBlank()) {
            return;
        }
        try {
            mchProfileMapper.updateReportStatus(po.tenantId, po.mchNo, "REPORTED");
        } catch (RuntimeException e) {
            log.warn("applyment report_status writeback failed applyNo={} err={}", po.applyNo,
                    e.getMessage());
        }
    }

    private void applyNonOpen(ApplymentPO po, String report, LocalDateTime now) {
        po.reportStatus = report;
        if (WxApplymentStateMapper.REJECTED.equals(report)
                || WxApplymentStateMapper.CANCELED.equals(report)) {
            // S04（§6.3 驳回可重提）：REJECTED 落 REJECTED 停留态（不再终态，
            // 补件后可 REJECTED→SUBMITTED 重入渠道 ② 步）；CANCELED 沿用原映射。
            po.step = "REJECTED";
            po.nextPollAt = null;
        } else if (WxApplymentStateMapper.UNSUBMITTED.equals(report)) {
            po.step = "SUBMITTED";
        } else if (WxApplymentStateMapper.NEED_SIGN.equals(report)) {
            po.step = "REPORTING";
        } else {
            po.step = "REPORTING";
        }
        po.submittedAt = po.submittedAt == null ? now : po.submittedAt;
    }

    /**
     * P-D3 P2（§4.13.2 驳回补件）：解析 {@code audit_detail}
     * （{@code param_name} + {@code reject_reason} 原文），落双层驳回原因——
     * 渠道原文进 {@code channel_reject_reason}，平台解释（动作建议）进
     * {@code platform_explain}。解析失败只告警，不阻塞回执落库。
     */
    private void parseAuditDetail(ApplymentPO po, String auditDetailJson) {
        if (auditDetailJson == null || auditDetailJson.isBlank()) {
            return;
        }
        try {
            com.fasterxml.jackson.databind.JsonNode root =
                    new com.fasterxml.jackson.databind.ObjectMapper().readTree(auditDetailJson);
            StringBuilder raw = new StringBuilder();
            StringBuilder explain = new StringBuilder();
            for (com.fasterxml.jackson.databind.JsonNode item : root) {
                String field = firstText(item, "param_name", "field", "field_name");
                String reason = firstText(item, "reject_reason", "reason");
                if (field == null && reason == null) {
                    continue;
                }
                if (raw.length() > 0) {
                    raw.append("; ");
                }
                raw.append(field == null ? "?" : field).append(": ")
                        .append(reason == null ? "" : reason);
                if (explain.length() > 0) {
                    explain.append("、");
                }
                explain.append(field == null ? "?" : field);
            }
            if (raw.length() > 0) {
                po.channelRejectReason = raw.length() > 2000
                        ? raw.substring(0, 2000) : raw.toString();
                po.platformExplain = ("请补正以下被驳回字段后重提："
                        + explain).substring(0, Math.min(512,
                        ("请补正以下被驳回字段后重提：" + explain).length()));
                if (po.rejectReason == null || po.rejectReason.isBlank()) {
                    po.rejectReason = "渠道驳回 " + (po.channelCode == null ? "" : po.channelCode)
                            + "，明细见 audit_detail";
                }
            }
        } catch (Exception e) {
            log.warn("audit_detail parse failed applyNo={} err={}", po.applyNo, e.getMessage());
        }
    }

    private static String firstText(com.fasterxml.jackson.databind.JsonNode node,
                                    String... fields) {
        for (String field : fields) {
            com.fasterxml.jackson.databind.JsonNode value = node.get(field);
            if (value != null && !value.isNull() && !value.asText().isBlank()) {
                return value.asText();
            }
        }
        return null;
    }

    /** 告警统一走 AlertApi；existsOpen 防刷屏，缺装配/失败只记日志不阻塞回执。 */
    private void raiseAlert(String ruleCode, String objectRef, String detail) {
        com.pay.milipay.contracts.govern.AlertApi alertApi =
                alertApiProvider == null ? null : alertApiProvider.getIfAvailable();
        if (alertApi == null || objectRef == null) {
            return;
        }
        try {
            if (!alertApi.existsOpen(ruleCode, objectRef)) {
                alertApi.raise(com.pay.milipay.contracts.govern.AlertApi.LEVEL_P2,
                        ruleCode, objectRef);
            }
        } catch (RuntimeException e) {
            log.warn("applyment alert raise failed rule={} ref={} err={}",
                    ruleCode, objectRef, e.getMessage());
        }
    }

    @Override
    public int pollOnce(int limit) {
        List<ApplymentPO> rows = applymentMapper.selectPollable(limit <= 0 ? 100 : limit);
        int processed = 0;
        for (ApplymentPO po : rows) {
            try {
                ChannelApplymentApi.ChannelApplymentView view = query(po.tenantId, po.sourceNo,
                        po.channelCode, po.businessCode, po.channelApplymentId);
                applyReceipt(po, view);
                processed++;
            } catch (AdapterNotReadyException | IllegalArgumentException e) {
                log.warn("applyment poll skipped applyNo={} err={}", po.applyNo, e.getMessage());
                po.nextPollAt = LocalDateTime.now().plusMinutes(5);
                applymentMapper.updateById(po);
            } catch (RuntimeException e) {
                log.warn("applyment poll failed applyNo={}", po.applyNo, e);
                po.nextPollAt = LocalDateTime.now().plusMinutes(5);
                applymentMapper.updateById(po);
            }
        }
        patrolActive();
        return processed;
    }

    /** P-D3：台账/回执一致性巡检——平台 ACTIVE 但渠道未 FINISHED 时冻结台账并告警。 */
    private void patrolActive() {
        if (mappingApi == null) {
            return;
        }
        for (ApplymentPO po : applymentMapper.selectActiveReceipt(50)) {
            try {
                ChannelApplymentApi.ChannelApplymentView view = query(po.tenantId, po.sourceNo,
                        po.channelCode, po.businessCode, po.channelApplymentId);
                if ("APPLYMENT_STATE_FINISHED".equalsIgnoreCase(view.rawState())
                        && view.subMchid() != null && !view.subMchid().isBlank()) {
                    continue;
                }
                log.warn("applyment consistency mismatch tenant={} mch={} state={}",
                        po.tenantId, po.mchNo, view.rawState());
                raiseAlert("APPLYMENT_CONSISTENCY_MISMATCH",
                        po.tenantId + ":" + po.mchNo + ":" + po.sourceNo,
                        "平台已开通但渠道未 FINISHED: " + view.rawState());
                if (po.mchNo != null && !po.mchNo.isBlank()) {
                    mappingApi.markStatusBySource(po.tenantId, po.mchNo, po.channelCode,
                            po.sourceNo, "FROZEN");
                }
            } catch (RuntimeException e) {
                log.warn("applyment consistency patrol failed applyNo={}", po.applyNo,
                        e.getMessage());
            }
        }
    }

    private ChannelAdapter resolve(String channelCode, String sourceNo) {
        if (adapterProvider == null || sourceNo == null || sourceNo.isBlank()) {
            throw new AdapterNotReadyException("进件缺少号源或适配器提供者: " + sourceNo);
        }
        return adapterProvider.resolveBySource(channelCode, sourceNo);
    }

    private static ChannelApplymentApi.ChannelApplymentView view(
            ChannelAdapter.ApplymentResult result) {
        return new ChannelApplymentApi.ChannelApplymentView(result.businessCode(),
                result.applymentId(), result.subMchid(), result.signUrl(), result.rawState(),
                result.stateMsg(), result.auditDetailJson(), result.finished());
    }

    private static String truncate(String value, int max) {
        if (value == null) {
            return null;
        }
        return value.length() <= max ? value : value.substring(0, max);
    }
}
