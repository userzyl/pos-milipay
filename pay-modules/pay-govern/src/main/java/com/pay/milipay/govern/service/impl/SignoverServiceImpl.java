package com.pay.milipay.govern.service.impl;

import com.pay.milipay.common.error.BizException;
import com.pay.milipay.common.error.CommonErrorCode;
import com.pay.milipay.contracts.govern.ApprovalApi;
import com.pay.milipay.govern.domain.lifecycle.MerchantSignover;
import com.pay.milipay.govern.repository.Query;
import com.pay.milipay.govern.repository.TenantSignoverRepository;
import com.pay.milipay.govern.repository.model.TenantSignoverPO;
import com.pay.milipay.govern.service.SignoverService;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Locale;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

/**
 * §5.5.9 转签实现。
 *
 * <p>关键取舍：第 4 条"在途归属"文档自标<b>待业务确认</b>，所以这里
 * 只把约定写进 {@code inFlightNote}（含来源条款），不加"必须归原服务商"的硬校验。
 * 报错替业务拍板的风险比"暂时不校验"更大。</p>
 */
@Service
@ConditionalOnProperty(prefix = "pay.govern", name = "enabled", havingValue = "true")
public class SignoverServiceImpl implements SignoverService {

    private static final Logger log = LoggerFactory.getLogger(SignoverServiceImpl.class);

    private static final List<String> OPEN_STATUSES =
            List.of("DRAFT", "CONFIRMING", "APPROVED");

    private final TenantSignoverRepository repository;
    private final ApprovalApi approvalApi;

    /** S09：操作日志契约（LogWriteApi 基础批）；未装配（单测）时跳过，写失败由实现方降级。 */
    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private org.springframework.beans.factory.ObjectProvider<
            com.pay.milipay.contracts.govern.LogWriteApi> logWriteApiProvider;

    public SignoverServiceImpl(TenantSignoverRepository repository, ApprovalApi approvalApi) {
        this.repository = repository;
        this.approvalApi = approvalApi;
    }

    @Override
    public SignoverView create(String signoverNo, MerchantSignover.Request request, String operator) {
        MerchantSignover.validate(request);
        if (signoverNo == null || signoverNo.isBlank()) {
            throw new BizException(CommonErrorCode.PARAM_MISSING, "转签单号必填");
        }
        TenantSignoverPO existing = repository.selectOne(new Query<TenantSignoverPO>()
                .eq("signover_no", signoverNo).last("LIMIT 1"));
        if (existing != null) {
            throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION,
                    "转签单号已存在: " + signoverNo);
        }
        long open = repository.selectCount(new Query<TenantSignoverPO>()
                .eq("tenant_id", request.tenantId())
                .eq("mch_no", request.mchNo())
                .eq("origin_sp_no", request.originSpNo())
                .in("status", OPEN_STATUSES));
        if (open > 0) {
            throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION,
                    "该商户已有进行中的转签单，不能重复发起");
        }

        TenantSignoverPO po = new TenantSignoverPO();
        LocalDateTime now = LocalDateTime.now();
        po.version = 0;
        po.createdAt = now;
        po.updatedAt = now;
        po.createdBy = operator == null ? "system" : operator;
        po.signoverNo = signoverNo;
        po.tenantId = request.tenantId();
        po.mchNo = request.mchNo();
        po.originSpNo = request.originSpNo();
        po.newSpNo = request.newSpNo();
        po.newSourceNo = request.newSourceNo();
        po.newSubMchNo = request.newSubMchNo();
        po.forced = request.force() ? 1 : 0;
        po.originConfirmed = confirmed(request, MerchantSignover.Party.ORIGIN_SP) ? 1 : 0;
        po.merchantConfirmed = confirmed(request, MerchantSignover.Party.MERCHANT) ? 1 : 0;
        po.newSpConfirmed = confirmed(request, MerchantSignover.Party.NEW_SP) ? 1 : 0;
        po.originRejectNote = rejectNote(request, MerchantSignover.Party.ORIGIN_SP);
        // 第 4 条：在途归属只落备注，不做硬校验
        po.inFlightOwner = request.inFlightOwner();
        po.inFlightNote = MerchantSignover.inFlightOwnerNote(request.inFlightOwner());
        po.status = allConfirmed(po) || request.force() ? "CONFIRMING" : "DRAFT";
        repository.insert(po);
        opLog(po.tenantId, operator, "CREATE", po.signoverNo,
                "发起转签：" + po.originSpNo + " → " + po.newSpNo + "，商户 " + po.mchNo);
        return toView(po);
    }

    @Override
    public SignoverView complete(String signoverNo, String approvalNo, String operator) {
        TenantSignoverPO po = require(signoverNo);
        if ("COMPLETED".equals(po.status)) {
            return toView(po);
        }
        if (!"CONFIRMING".equals(po.status) && !"APPROVED".equals(po.status)) {
            throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION,
                    "只有三方确认齐全的转签单可完成，当前: " + po.status);
        }
        if (approvalNo == null || approvalNo.isBlank()) {
            // S09 两段式：未携带审批单号 → 现场创建审批单（DRAFT，ref_no=转签单号）并拒绝执行；
            // 审批通过后携带审批单号重试。审批契约未装配时保持既有 PARAM_MISSING 口径。
            if (approvalApi == null) {
                throw new BizException(CommonErrorCode.PARAM_MISSING, "完成转签必须关联审批单号");
            }
            // 两段式幂等去重（39 号清单遗留 5）：已有未决审批单直接复用单号提示，不重复建 DRAFT
            String pending = approvalApi.findPendingByRef("SIGNOVER", signoverNo);
            if (pending != null && !pending.isBlank()) {
                throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION,
                        "该转签单已有未决审批单 " + pending + "（绑定转签单 " + signoverNo + "），"
                                + "审批通过后携带审批单号重试，勿重复发起");
            }
            String created = approvalApi.createApproval(new ApprovalApi.CreateCommand(
                    "SIGNOVER", signoverNo, po.tenantId, null,
                    po.createdBy == null || po.createdBy.isBlank() ? "system" : po.createdBy,
                    List.of("ADMIN"),
                    "完成转签（转签单 " + signoverNo + "）",
                    "转签完成须审批确认：原服务商 " + po.originSpNo + " → 新服务商 " + po.newSpNo
                            + "，商户 " + po.mchNo));
            throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION,
                    "完成转签审批单已创建 " + created + "（绑定转签单 " + signoverNo + "），"
                            + "审批通过后携带审批单号重试");
        }
        // P1-17：审批单交叉验证（存在 + APPROVED + ref_no=转签单号），未装配同样拒绝
        if (approvalApi == null) {
            throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION, "审批单无效或未通过");
        }
        approvalApi.assertApproved(null, signoverNo, approvalNo);
        LocalDateTime now = LocalDateTime.now();
        po.status = "COMPLETED";
        po.approvalNo = approvalNo;
        po.effectiveAt = now;
        // 第 3 条历史不变：冻结归属快照时刻，历史不回算
        po.historyFrozenAt = now;
        po.updatedAt = now;
        po.updatedBy = operator;
        po.version = po.version == null ? 1 : po.version + 1;
        repository.updateById(po);
        // S09：转签已执行，审批单置 EXECUTED 防重放；回写失败只留痕（转签单已终态，不会重放）
        try {
            approvalApi.markExecuted(approvalNo);
        } catch (RuntimeException e) {
            log.error("转签审批单执行状态回写失败 approvalNo={}", approvalNo, e);
        }
        opLog(po.tenantId, operator, "COMPLETE", po.signoverNo,
                "完成转签：" + po.originSpNo + " → " + po.newSpNo + "，审批单 " + approvalNo);
        return toView(po);
    }

    @Override
    public SignoverView detail(String signoverNo) {
        return toView(require(signoverNo));
    }

    @Override
    public List<SignoverView> listByOriginSp(String originSpNo, String status) {
        Query<TenantSignoverPO> query = new Query<TenantSignoverPO>()
                .eq("origin_sp_no", originSpNo);
        if (status != null && !status.isBlank()) {
            query.eq("status", status.toUpperCase(Locale.ROOT));
        }
        return repository.selectList(query.orderByDesc("id")).stream().map(this::toView).toList();
    }

    @Override
    public void assertClearanceAllowed(String originSpNo) {
        long unfinished = repository.selectCount(new Query<TenantSignoverPO>()
                .eq("origin_sp_no", originSpNo)
                .in("status", OPEN_STATUSES));
        // 第 1717 行：转签完成前原服务商不得被清退
        MerchantSignover.assertServiceProviderClearanceAllowed(false, unfinished > 0);
    }

    private TenantSignoverPO require(String signoverNo) {
        TenantSignoverPO po = repository.selectOne(new Query<TenantSignoverPO>()
                .eq("signover_no", signoverNo).last("LIMIT 1"));
        if (po == null) {
            throw new BizException(CommonErrorCode.RESOURCE_NOT_FOUND, "转签单不存在: " + signoverNo);
        }
        return po;
    }

    private static boolean confirmed(MerchantSignover.Request request, MerchantSignover.Party party) {
        return request.confirmations() != null && request.confirmations().stream()
                .anyMatch(c -> c != null && c.party() == party && c.confirmed());
    }

    private static String rejectNote(MerchantSignover.Request request, MerchantSignover.Party party) {
        return request.confirmations() == null ? null : request.confirmations().stream()
                .filter(c -> c != null && c.party() == party && !c.confirmed())
                .map(MerchantSignover.Confirmation::rejectNote)
                .findFirst().orElse(null);
    }

    private static boolean allConfirmed(TenantSignoverPO po) {
        return Integer.valueOf(1).equals(po.originConfirmed)
                && Integer.valueOf(1).equals(po.merchantConfirmed)
                && Integer.valueOf(1).equals(po.newSpConfirmed);
    }

    private SignoverView toView(TenantSignoverPO po) {
        return new SignoverView(po.signoverNo, po.tenantId, po.mchNo, po.originSpNo, po.newSpNo,
                po.newSourceNo, po.newSubMchNo, po.status, Integer.valueOf(1).equals(po.forced),
                po.inFlightOwner, po.inFlightNote, po.originRejectNote);
    }

    /** S09：操作日志（LogWriteApi 契约）——操作人/动作/对象/摘要；未装配跳过，失败由实现方降级。 */
    private void opLog(String tenantId, String operator, String action, String targetRef,
                       String summary) {
        com.pay.milipay.contracts.govern.LogWriteApi writer = logWriteApiProvider == null
                ? null : logWriteApiProvider.getIfAvailable();
        if (writer == null) {
            return;
        }
        writer.appendOpLog(new com.pay.milipay.contracts.govern.LogWriteApi.OpLogEntry(
                tenantId, operator == null || operator.isBlank() ? "system" : operator,
                "SIGNOVER", action, targetRef, null, summary,
                com.pay.milipay.common.trace.TraceContext.traceId()));
    }
}
