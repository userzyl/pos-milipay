package com.pay.milipay.merchant.service.impl;

import com.pay.milipay.common.error.BizException;
import com.pay.milipay.common.error.CommonErrorCode;
import com.pay.milipay.merchant.repository.DeactivateOrderItemRepository;
import com.pay.milipay.merchant.repository.DeactivateOrderRepository;
import com.pay.milipay.merchant.repository.MchProfileRepository;
import com.pay.milipay.merchant.repository.Query;
import com.pay.milipay.merchant.repository.model.DeactivateOrderItemPO;
import com.pay.milipay.merchant.repository.model.DeactivateOrderPO;
import com.pay.milipay.merchant.repository.model.MchProfilePO;
import com.pay.milipay.merchant.service.DeactivationService;
import com.pay.milipay.merchant.service.MerchantStatusApplyService;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 停用/恢复申请实现（§6.13.2）。
 *
 * <p>状态机：DRAFT →（六步推进）PENDING_APPROVAL → COMPLETED / REJECTED；
 * 审批通过前可 WITHDRAWN。恢复申请单独走 RESTORE 类型，由平台复核后把商户状态回 ACTIVE。</p>
 *
 * <p>影响面预览：在途笔数优先取交易域 {@code TradeQueryApi.countInFlight}（可选装配）；
 * 金额/未结退款/待分账/争议取作业单条目（逐号源登记）。交易域未装配时只返回已知值，
 * 并由调用方在 UI 提示"在途明细以执行阶段逐笔确认为准"。</p>
 */
@Service
@ConditionalOnProperty(prefix = "pay.merchant", name = "enabled", havingValue = "true")
public class MerchantStatusApplyServiceImpl implements MerchantStatusApplyService {

    private static final Set<String> ACTIVE_STATUSES =
            Set.of("DRAFT", "IN_PROGRESS", "PENDING_APPROVAL");
    private static final Set<String> WITHDRAWABLE =
            Set.of("DRAFT", "IN_PROGRESS", "PENDING_APPROVAL");

    private final DeactivationService deactivationService;
    private final DeactivateOrderRepository orderRepository;
    private final DeactivateOrderItemRepository itemRepository;
    private final MchProfileRepository mchRepository;
    private final ObjectProvider<com.pay.milipay.contracts.trade.TradeQueryApi> tradeQueryApiProvider;

    public MerchantStatusApplyServiceImpl(
            DeactivationService deactivationService,
            DeactivateOrderRepository orderRepository,
            DeactivateOrderItemRepository itemRepository,
            MchProfileRepository mchRepository,
            ObjectProvider<com.pay.milipay.contracts.trade.TradeQueryApi> tradeQueryApiProvider) {
        this.deactivationService = deactivationService;
        this.orderRepository = orderRepository;
        this.itemRepository = itemRepository;
        this.mchRepository = mchRepository;
        this.tradeQueryApiProvider = tradeQueryApiProvider;
    }

    @Override
    public PreviewRow preview(String tenantId, String mchNo) {
        MchProfilePO mch = requireMch(tenantId, mchNo);
        long inflightCount = mch.tenantId == null ? 0L : inflightCount(mch.tenantId, mch.mchNo);
        long inflightAmount = 0L;
        long unsettledRefund = 0L;
        long unsettledSplit = 0L;
        int openDispute = 0;
        DeactivateOrderPO latest = latestOrder(mch.mchNo, null);
        if (latest != null) {
            for (DeactivateOrderItemPO item : itemRepository.selectList(
                    new Query<DeactivateOrderItemPO>().eq("op_no", latest.opNo))) {
                inflightAmount += item.inflightAmount == null ? 0L : item.inflightAmount;
                unsettledRefund += item.unsettledRefund == null ? 0L : item.unsettledRefund;
                unsettledSplit += item.unsettledSplit == null ? 0L : item.unsettledSplit;
                openDispute += item.openDispute == null ? 0 : item.openDispute;
                inflightCount = Math.max(inflightCount,
                        item.inflightCount == null ? 0 : item.inflightCount);
            }
        }
        String pending = latest == null || !ACTIVE_STATUSES.contains(latest.status)
                ? null : latest.opNo;
        return new PreviewRow(mch.mchNo, mch.mchName, mch.tenantId, inflightCount, inflightAmount,
                unsettledRefund, unsettledSplit, openDispute, pending);
    }

    @Override
    public List<PreviewRow> previewBatch(List<String> mchNos, String tenantId, String spTenantId) {
        if (mchNos == null || mchNos.isEmpty()) {
            throw new BizException(CommonErrorCode.PARAM_MISSING, "mch_nos 不能为空");
        }
        List<PreviewRow> rows = new ArrayList<>();
        for (String mchNo : mchNos) {
            MchProfilePO mch = requireMch(tenantId, mchNo);
            if (spTenantId != null && !spTenantId.isBlank()) {
                assertOwned(mch, spTenantId);
            }
            rows.add(preview(mch.tenantId, mchNo));
        }
        return rows;
    }

    @Override
    @Transactional
    public ApplyResult apply(ApplyCommand command) {
        if (command == null) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        // §6.13.2 表单必填：附件 / 拟生效时间 / 通知方式 / 影响面确认勾选，缺一拒绝。
        if (isBlank(command.reasonCode())) {
            throw new BizException(CommonErrorCode.PARAM_MISSING, "停用原因码必填");
        }
        if (isBlank(command.attachments())) {
            throw new BizException(CommonErrorCode.PARAM_MISSING, "事实依据附件必填");
        }
        if (command.plannedEffectiveAt() == null) {
            throw new BizException(CommonErrorCode.PARAM_MISSING, "拟生效时间必填");
        }
        if (isBlank(command.notifyMethod())) {
            throw new BizException(CommonErrorCode.PARAM_MISSING, "通知方式必填");
        }
        if (!command.impactConfirmed()) {
            throw new BizException(CommonErrorCode.PARAM_MISSING, "必须先确认影响面预览");
        }
        MchProfilePO mch = requireMch(command.tenantId(), command.mchNo());
        if (command.applicantRole() != null && "SELF".equalsIgnoreCase(command.applicantRole())) {
            assertOwned(mch, command.tenantId());
            // 不能停用服务商自身主体（§6.13.2 校验）。
            if (mch.mchNo.equals(command.tenantId())) {
                throw new BizException(CommonErrorCode.NO_PERMISSION, "不能停用服务商自身主体");
            }
        }
        boolean restore = "RESTORE".equalsIgnoreCase(command.applyType());
        DeactivateOrderPO existing = latestOrder(mch.mchNo, null);
        if (existing != null && ACTIVE_STATUSES.contains(existing.status)) {
            // 同一商户已有在途申请：返回原申请单号，不重复建单（§6.13.2）。
            return new ApplyResult(existing.opNo, existing.status, true);
        }
        PreviewRow preview = preview(mch.tenantId, mch.mchNo);
        if (!restore && preview.inflightCount() > 0 && !command.inFlightConfirmed()) {
            throw new BizException(CommonErrorCode.PARAM_MISSING,
                    "存在在途交易 " + preview.inflightCount() + " 笔，必须逐笔确认后才能提交");
        }
        if (restore && !"SUSPENDED".equals(mch.status)) {
            throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION,
                    "只有已停用商户可发起恢复申请，当前: " + mch.status);
        }
        DeactivateOrderPO po;
        if (restore) {
            po = newOrder(mch, command, "RESTORE");
            po.stage = DeactivationService.Stage.READONLY.order();
            po.status = "PENDING_APPROVAL";
            orderRepository.insert(po);
        } else {
            DeactivationService.OpenCommand open = new DeactivationService.OpenCommand(
                    DeactivationService.SubjectType.MCH, DeactivationService.DeactivateType.SUSPEND,
                    command.tenantId(), command.mchNo(), command.reasonCode(), command.reason(),
                    command.submitter(), command.applicantRole(), command.approvalNo());
            DeactivationService.OrderView view =
                    command.applicantRole() != null && "SELF".equalsIgnoreCase(command.applicantRole())
                            ? deactivationService.openForServiceProvider(open, command.tenantId())
                            : deactivationService.open(open);
            po = orderRepository.selectOne(new Query<DeactivateOrderPO>()
                    .eq("op_no", view.opNo()).last("LIMIT 1"));
            if (po == null) {
                throw new BizException(CommonErrorCode.DEPENDENCY_UNAVAILABLE, "停用申请单落库失败");
            }
            po.applyType = "SUSPEND";
            po.attachments = command.attachments();
            po.plannedEffectiveAt = command.plannedEffectiveAt();
            po.notifyMethod = command.notifyMethod();
            po.updatedAt = LocalDateTime.now();
            orderRepository.updateById(po);
        }
        return new ApplyResult(po.opNo, po.status, false);
    }

    @Override
    @Transactional
    public ApplyResult withdraw(String opNo, String reason, String operator, String spTenantId) {
        DeactivateOrderPO po = requireOrder(opNo);
        if (!WITHDRAWABLE.contains(po.status)) {
            throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION,
                    "审批通过后不可撤回，只能走恢复申请；当前状态: " + po.status);
        }
        if (spTenantId != null && !spTenantId.isBlank()) {
            MchProfilePO mch = mchRepository.selectOne(new Query<MchProfilePO>()
                    .eq("mch_no", po.subjectNo).orderByDesc("id").last("LIMIT 1"));
            assertOwned(mch, spTenantId);
        }
        po.status = "WITHDRAWN";
        po.withdrawnAt = LocalDateTime.now();
        po.remark = isBlank(reason) ? po.remark : reason;
        po.updatedAt = LocalDateTime.now();
        po.updatedBy = isBlank(operator) ? "system" : operator;
        orderRepository.updateById(po);
        return new ApplyResult(po.opNo, po.status, false);
    }

    @Override
    @Transactional
    public ApplyResult approveRestore(String opNo, boolean approved, String remark, String operator) {
        DeactivateOrderPO po = requireOrder(opNo);
        if (!"RESTORE".equals(po.applyType)) {
            throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION,
                    "该申请单不是恢复申请: " + opNo);
        }
        if (!"PENDING_APPROVAL".equals(po.status)) {
            throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION,
                    "只有审批中的恢复申请可复核，当前: " + po.status);
        }
        po.approver = operator;
        po.remark = remark;
        po.updatedAt = LocalDateTime.now();
        if (approved) {
            MchProfilePO mch = mchRepository.selectOne(new Query<MchProfilePO>()
                    .eq("tenant_id", po.tenantId).eq("mch_no", po.subjectNo)
                    .orderByDesc("id").last("LIMIT 1"));
            if (mch == null) {
                throw new BizException(CommonErrorCode.RESOURCE_NOT_FOUND, "商户不存在");
            }
            mch.status = "ACTIVE";
            mch.updatedAt = LocalDateTime.now();
            mch.updatedBy = isBlank(operator) ? "system" : operator;
            mch.version = mch.version == null ? 1 : mch.version + 1;
            mchRepository.updateById(mch);
            po.status = "COMPLETED";
        } else {
            po.status = "REJECTED";
        }
        orderRepository.updateById(po);
        return new ApplyResult(po.opNo, po.status, false);
    }

    private DeactivateOrderPO newOrder(MchProfilePO mch, ApplyCommand command, String applyType) {
        DeactivateOrderPO po = new DeactivateOrderPO();
        LocalDateTime now = LocalDateTime.now();
        po.version = 0;
        po.createdAt = now;
        po.updatedAt = now;
        po.createdBy = isBlank(command.submitter()) ? "system" : command.submitter();
        po.opNo = "DO" + now.format(DateTimeFormatter.ofPattern("yyyyMMddHHmmss"))
                + UUID.randomUUID().toString().substring(0, 4);
        po.subjectType = "MCH";
        po.deactivateType = "SUSPEND";
        po.applyType = applyType;
        po.tenantId = mch.tenantId;
        po.subjectNo = mch.mchNo;
        po.reasonCode = command.reasonCode();
        po.reason = command.reason();
        po.attachments = command.attachments();
        po.plannedEffectiveAt = command.plannedEffectiveAt();
        po.notifyMethod = command.notifyMethod();
        po.submitter = po.createdBy;
        po.applicantRole = isBlank(command.applicantRole()) ? "PLATFORM" : command.applicantRole();
        po.inflightOwnerOk = 0;
        po.closeCombineRequired = 0;
        po.combineClosed = 0;
        po.settlementCleared = 0;
        po.approvalNo = command.approvalNo();
        return po;
    }

    private DeactivateOrderPO latestOrder(String mchNo, String applyType) {
        Query<DeactivateOrderPO> query = new Query<DeactivateOrderPO>()
                .eq("subject_type", "MCH").eq("subject_no", mchNo);
        if (applyType != null) {
            query.eq("apply_type", applyType);
        }
        return orderRepository.selectOne(query.orderByDesc("id").last("LIMIT 1"));
    }

    private DeactivateOrderPO requireOrder(String opNo) {
        if (isBlank(opNo)) {
            throw new BizException(CommonErrorCode.PARAM_MISSING, "op_no 必填");
        }
        DeactivateOrderPO po = orderRepository.selectOne(new Query<DeactivateOrderPO>()
                .eq("op_no", opNo).last("LIMIT 1"));
        if (po == null) {
            throw new BizException(CommonErrorCode.RESOURCE_NOT_FOUND, "申请单不存在");
        }
        return po;
    }

    private MchProfilePO requireMch(String tenantId, String mchNo) {
        if (isBlank(mchNo)) {
            throw new BizException(CommonErrorCode.PARAM_MISSING, "mch_no 必填");
        }
        // 商户号全局唯一：先按 mch_no 取，再按数据域校验。
        // 服务商视图传的是服务商租户号，不能拿它当商户 tenant_id 直接过滤。
        MchProfilePO mch = mchRepository.selectOne(new Query<MchProfilePO>()
                .eq("mch_no", mchNo).orderByDesc("id").last("LIMIT 1"));
        if (mch == null) {
            throw new BizException(CommonErrorCode.RESOURCE_NOT_FOUND, "商户不存在或不属于当前主体");
        }
        if (tenantId != null && !tenantId.isBlank()
                && !tenantId.equals(mch.tenantId) && !tenantId.equals(mch.spNo)) {
            throw new BizException(CommonErrorCode.RESOURCE_NOT_FOUND, "商户不存在或不属于当前主体");
        }
        return mch;
    }

    /** 服务商只能操作名下商户；越权返回 404 同形，不泄露存在性。 */
    private void assertOwned(MchProfilePO mch, String spTenantId) {
        if (mch == null || !spTenantId.equals(mch.spNo) && !spTenantId.equals(mch.tenantId)) {
            throw new BizException(CommonErrorCode.RESOURCE_NOT_FOUND, "商户不存在或不属于当前主体");
        }
    }

    private long inflightCount(String tenantId, String mchNo) {
        com.pay.milipay.contracts.trade.TradeQueryApi api =
                tradeQueryApiProvider == null ? null : tradeQueryApiProvider.getIfAvailable();
        if (api == null) {
            return 0L;
        }
        try {
            return api.countInFlight(tenantId, mchNo);
        } catch (RuntimeException e) {
            return 0L;
        }
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }
}
