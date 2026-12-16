package com.pay.milipay.merchant.service.impl;

import com.pay.milipay.common.error.BizException;
import com.pay.milipay.common.error.CommonErrorCode;
import com.pay.milipay.contracts.govern.CancellationGateApi;
import com.pay.milipay.merchant.repository.DeactivateOrderItemRepository;
import com.pay.milipay.merchant.repository.DeactivateOrderRepository;
import com.pay.milipay.merchant.repository.DirectProfileRepository;
import com.pay.milipay.merchant.repository.MchProfileRepository;
import com.pay.milipay.merchant.repository.Query;
import com.pay.milipay.merchant.repository.Update;
import com.pay.milipay.merchant.repository.model.DeactivateOrderItemPO;
import com.pay.milipay.merchant.repository.model.DeactivateOrderPO;
import com.pay.milipay.merchant.repository.model.DirectProfilePO;
import com.pay.milipay.merchant.repository.model.MchProfilePO;
import com.pay.milipay.merchant.service.DeactivationService;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 停用作业链实现（§5.5 / B-01）。
 *
 * <p>六步顺序在 {@link #advance} 里逐段校验；每段的前置不达成直接拒绝，
 * 并返回"缺什么"，让运营能按文档路径补齐，而不是把停用做成"永远停不掉"或"停完留悬案"。</p>
 *
 * <p>关键判定（改代码前先读）：
 * <ul>
 *   <li>② 允许有在途，但<b>每笔必须有归属人</b>（{@code inflightOwnerOk}）；</li>
 *   <li>③ 强制终态申报<b>必须双人</b>（申报人 ≠ 复核人）且带渠道证据；</li>
 *   <li>④ 四项承接岗位缺一不可；</li>
 *   <li>⑤ 保留需期限、撤销需回执号 + 审批单号；</li>
 *   <li>直连停用前必须<b>先关合单</b>（§7.1.4）；</li>
 *   <li>真正改主体状态只发生在 {@link #approve}；其余阶段不动 status。</li>
 * </ul></p>
 */
@Service
@ConditionalOnProperty(prefix = "pay.merchant", name = "enabled", havingValue = "true")
public class DeactivationServiceImpl implements DeactivationService {

    private static final Logger log = LoggerFactory.getLogger(DeactivationServiceImpl.class);

    private static final List<String> FINAL_STATUSES = List.of("COMPLETED", "CANCELLED", "REJECTED");

    private final DeactivateOrderRepository orderRepository;
    private final DeactivateOrderItemRepository itemRepository;
    private final MchProfileRepository mchProfileRepository;
    private final DirectProfileRepository directProfileRepository;
    private final ObjectProvider<CancellationGateApi> cancellationGateApiProvider;

    /** F08：服务商状态写回与账号停用；未装配（单测）时跳过。 */
    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private com.pay.milipay.merchant.repository.SpProfileRepository spProfileRepository;

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private org.springframework.beans.factory.ObjectProvider<com.pay.milipay.contracts.identity.IdentityApi>
            identityApiProvider;

    /** P1-18：租户生命周期契约（pay-govern 六态机）；未装配时租户级停用拒绝。 */
    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private org.springframework.beans.factory.ObjectProvider<
            com.pay.milipay.contracts.govern.TenantLifecycleApi> tenantLifecycleApiProvider;

    /** P1-17 收尾：撤销报备审批单交叉验证；未装配时拒绝（fail-closed）。 */
    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private org.springframework.beans.factory.ObjectProvider<
            com.pay.milipay.contracts.govern.ApprovalApi> approvalApiProvider;

    /** S09：操作日志契约（LogWriteApi 基础批）；未装配（单测）时跳过，写失败由实现方降级。 */
    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private org.springframework.beans.factory.ObjectProvider<
            com.pay.milipay.contracts.govern.LogWriteApi> logWriteApiProvider;

    public DeactivationServiceImpl(DeactivateOrderRepository orderRepository,
                                   DeactivateOrderItemRepository itemRepository,
                                   MchProfileRepository mchProfileRepository,
                                   DirectProfileRepository directProfileRepository) {
        this(orderRepository, itemRepository, mchProfileRepository, directProfileRepository, null);
    }

    @Autowired
    public DeactivationServiceImpl(DeactivateOrderRepository orderRepository,
                                   DeactivateOrderItemRepository itemRepository,
                                   MchProfileRepository mchProfileRepository,
                                   DirectProfileRepository directProfileRepository,
                                   ObjectProvider<CancellationGateApi> cancellationGateApiProvider) {
        this.orderRepository = orderRepository;
        this.itemRepository = itemRepository;
        this.mchProfileRepository = mchProfileRepository;
        this.directProfileRepository = directProfileRepository;
        this.cancellationGateApiProvider = cancellationGateApiProvider;
    }

    @Override
    @Transactional
    public OrderView open(OpenCommand command) {
        return doOpen(command);
    }

    /**
     * 服务商侧发起商户停用：先校验商户归属，再走与平台侧相同的开单逻辑（P0-21）。
     *
     * <p>越权面：服务商只能停用自己名下商户。归属校验放在服务层，
     * 因为 Controller 不允许依赖 Repository（F10 §12.1 #2）。
     * 拒绝时必须在建单之前抛出，保证零副作用。</p>
     */
    @Override
    @Transactional
    public OrderView openForServiceProvider(OpenCommand command, String spTenantId) {
        if (command == null || command.subjectType() != SubjectType.MCH) {
            // 该入口只承接服务商对名下商户的停用，其它主体类型一律拒绝
            throw new BizException(CommonErrorCode.NO_PERMISSION);
        }
        // F07 / R-6.13.1-08：服务商不得发起清退/注销（服务层二次校验，防其它入口复用）
        if (command.deactivateType() != null && command.deactivateType() != DeactivateType.SUSPEND) {
            throw new BizException(CommonErrorCode.NO_PERMISSION,
                    "服务商只能发起停用，不能清退或注销");
        }
        assertMerchantOwnedBy(command.tenantId(), command.subjectNo(), spTenantId);
        return doOpen(command);
    }

    private OrderView doOpen(OpenCommand command) {
        if (command == null || command.subjectType() == null || command.deactivateType() == null
                || isBlank(command.tenantId()) || isBlank(command.subjectNo())) {
            throw new BizException(CommonErrorCode.PARAM_MISSING, "主体类型、停用类型、租户、主体编号必填");
        }
        if (isBlank(command.reasonCode())) {
            throw new BizException(CommonErrorCode.PARAM_MISSING, "停用原因码必填");
        }
        // 直连停用必须先关合单（§7.1.4）：能力还开着就停用，会留下"停用但能下单"的裂缝
        boolean closeCombineRequired = command.subjectType() == SubjectType.DM;
        if (closeCombineRequired) {
            assertCombineClosed(command.tenantId(), command.subjectNo());
        }
        assertNoActiveOrder(command.subjectType(), command.tenantId(), command.subjectNo());

        DeactivateOrderPO po = new DeactivateOrderPO();
        LocalDateTime now = LocalDateTime.now();
        po.version = 0;
        po.createdAt = now;
        po.updatedAt = now;
        po.createdBy = blankToDefault(command.submitter(), "system");
        po.opNo = "DO" + now.format(java.time.format.DateTimeFormatter.ofPattern("yyyyMMddHHmmss"))
                + UUID.randomUUID().toString().substring(0, 4);
        po.subjectType = command.subjectType().name();
        po.deactivateType = command.deactivateType().name();
        po.tenantId = command.tenantId();
        po.subjectNo = command.subjectNo();
        po.stage = Stage.FREEZE_ENTRY.order();
        po.status = "DRAFT";
        po.reasonCode = command.reasonCode();
        po.reason = command.reason();
        po.submitter = blankToDefault(command.submitter(), "system");
        po.applicantRole = blankToDefault(command.applicantRole(), "PLATFORM");
        po.inflightOwnerOk = 0;
        po.closeCombineRequired = closeCombineRequired ? 1 : 0;
        po.combineClosed = closeCombineRequired ? 1 : 0;
        po.settlementCleared = 0;
        po.approvalNo = command.approvalNo();
        orderRepository.insert(po);
        opLog(po.tenantId, po.submitter, "OPEN", po.opNo,
                "发起停用：" + po.subjectType + " " + po.subjectNo + "，类型 " + po.deactivateType
                        + "，原因码 " + po.reasonCode);
        return toView(po);
    }

    /**
     * 推进阶段。 只允许前进（不可回退），且必须补齐当前阶段的前置。
     */
    @Override
    @Transactional
    public OrderView advance(AdvanceCommand command) {
        if (command == null || isBlank(command.opNo()) || command.toStage() == null) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        DeactivateOrderPO po = require(command.opNo());
        if (FINAL_STATUSES.contains(po.status)) {
            throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION,
                    "作业单已终态，禁止推进: " + po.status);
        }
        int current = po.stage == null ? 1 : po.stage;
        int target = command.toStage().order();
        if (target != current + 1) {
            throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION,
                    "阶段只能逐级推进：当前 " + current + " → 目标必须是 " + (current + 1));
        }
        switch (command.toStage()) {
            case IN_FLIGHT -> {
                // ① 冻结入口：记录冻结时刻即视为入口已冻结（真正的冻结在下单校验里读主体状态）
                po.frozenAt = LocalDateTime.now();
                po.status = "IN_PROGRESS";
            }
            case DECLARATION -> {
                // ② 在途清单：允许非零，但每笔必须有归属人
                assertInflightOwned(po, command.inFlight());
                po.inflightJson = serializeInflight(command.inFlight());
                po.inflightOwnerOk = 1;
            }
            case HOLDER -> {
                // ③ 强制终态申报：未收敛的必须双人申报
                assertDeclarationComplete(po, command.declaration());
                po.declarationJson = serializeDeclaration(command.declaration());
            }
            case REPORT_DISPOSITION -> {
                // ④ 四项承接岗位缺一不可
                assertHolderComplete(command.holder());
                po.holderJson = serializeHolder(command.holder());
            }
            case READONLY -> {
                // ⑤ 报备去留：逐号源，保留需期限，撤销需回执
                assertReportsComplete(po, command.reports());
                po.reportJson = serializeReports(command.reports());
                saveItems(po, command.reports());
            }
            default -> throw new BizException(CommonErrorCode.PARAM_MISSING, "未知阶段");
        }
        po.stage = target;
        po.updatedAt = LocalDateTime.now();
        po.updatedBy = blankToDefault(command.operator(), "system");
        po.version = po.version == null ? 1 : po.version + 1;
        if (target == Stage.READONLY.order()) {
            // ⑥ 只读：记录生效时刻；此时主体状态仍不变，等 approve
            po.readonlyAt = LocalDateTime.now();
            po.status = "PENDING_APPROVAL";
        }
        orderRepository.updateById(po);
        if (target == Stage.READONLY.order()) {
            // S09：阶段推进成功 = 撤销报备已执行，防重放回写
            markRevokeApprovalsExecuted(command.reports());
            opLog(po.tenantId, command.operator(), "ADVANCE_READONLY", po.opNo,
                    "停用作业单推进至只读（撤销报备已执行）");
        } else {
            opLog(po.tenantId, command.operator(), "ADVANCE", po.opNo,
                    "停用作业单推进：" + po.subjectNo + " 至阶段 " + target);
        }
        return toView(po);
    }

    /**
     * 审批：通过才改主体状态（禁止裸改 status 的唯一合法出口）。
     *
     * <p>跨库写入：主体状态在租户库、作业单在平台库，单事务管理器无法覆盖两库，
     * 故本方法不开事务，且顺序固定为「先写主体、后写作业单」——
     * 主体写成功而作业单写失败时作业单仍是 PENDING_APPROVAL，可重试；
     * 反过来会留下「作业单已完成但主体未停用」的假完成。</p>
     */
    @Override
    public OrderView approve(String opNo, String approver, boolean approved, String remark) {
        DeactivateOrderPO po = require(opNo);
        if (!"PENDING_APPROVAL".equals(po.status)) {
            throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION,
                    "只有 PENDING_APPROVAL 可审批，当前: " + po.status);
        }
        if (isBlank(approver)) {
            throw new BizException(CommonErrorCode.PARAM_MISSING, "审批人必填");
        }
        if (approver.equals(po.submitter)) {
            throw new BizException(CommonErrorCode.NO_PERMISSION, "审批人不能与发起人相同");
        }
        po.approver = approver;
        po.remark = remark;
        po.updatedAt = LocalDateTime.now();
        if (approved) {
            applySubjectStatus(po);
            po.status = "COMPLETED";
        } else {
            po.status = "REJECTED";
        }
        orderRepository.updateById(po);
        opLog(po.tenantId, approver, approved ? "APPROVE" : "REJECT", po.opNo,
                "停用审批" + (approved ? "通过" : "驳回") + "：" + po.subjectNo
                        + (remark == null || remark.isBlank() ? "" : "，备注 " + remark));
        return toView(po);
    }

    @Override
    public OrderView detail(String opNo) {
        return toView(require(opNo));
    }

    @Override
    public List<ItemView> items(String opNo) {
        return itemRepository.selectList(new Query<DeactivateOrderItemPO>().eq("op_no", opNo))
                .stream().map(this::toItemView).toList();
    }

    @Override
    public List<OrderView> list(String tenantId, String subjectType, String subjectNo, String status) {
        Query<DeactivateOrderPO> query = new Query<>();
        if (!isBlank(tenantId)) {
            query.eq("tenant_id", tenantId);
        }
        if (!isBlank(subjectType)) {
            query.eq("subject_type", subjectType.toUpperCase(Locale.ROOT));
        }
        if (!isBlank(subjectNo)) {
            query.eq("subject_no", subjectNo);
        }
        if (!isBlank(status)) {
            query.eq("status", status.toUpperCase(Locale.ROOT));
        }
        return orderRepository.selectList(query.orderByDesc("id")).stream().map(this::toView).toList();
    }

    // ===== 前置校验 =====

    /** ② 在途清单：允许非零，但每笔必须有归属人（§5.5.2「② 在途作业」）。 */
    private void assertInflightOwned(DeactivateOrderPO po, List<InFlightItem> items) {
        if (items == null) {
            return;
        }
        for (InFlightItem item : items) {
            if (item == null) {
                continue;
            }
            if (isBlank(item.owner())) {
                throw new BizException(CommonErrorCode.PARAM_MISSING,
                        "在途 " + item.bizType() + " " + item.bizNo() + " 缺少归属人，"
                                + "允许停用但必须指派处置人");
            }
        }
    }

    /** ③ 未收敛兜底：强制终态申报必须双人且带渠道证据。 */
    private void assertDeclarationComplete(DeactivateOrderPO po, Declaration declaration) {
        if (declaration == null) {
            // 无未收敛单据时允许跳过（§5.5.2「③ 未收敛兜底」是按需触发）
            return;
        }
        if (isBlank(declaration.channelEvidence())) {
            throw new BizException(CommonErrorCode.PARAM_MISSING,
                    "强制终态申报必须提供渠道侧核实证据（截图/回执/工单号）");
        }
        if (isBlank(declaration.approver()) || isBlank(declaration.reviewer())
                || declaration.approver().equals(declaration.reviewer())) {
            throw new BizException(CommonErrorCode.NO_PERMISSION,
                    "强制终态申报必须双人（申报人 ≠ 复核人），系统不得自动判断成败");
        }
    }

    /** ④ 义务承接人：退款、对账、结算、分润四项各有承接岗位。 */
    private void assertHolderComplete(Holder holder) {
        if (holder == null || isBlank(holder.refundHolder()) || isBlank(holder.reconHolder())
                || isBlank(holder.settleHolder()) || isBlank(holder.profitHolder())) {
            throw new BizException(CommonErrorCode.PARAM_MISSING,
                    "退款/对账/结算/分润四项承接岗位缺一不可");
        }
    }

    /** ⑤ 报备去留：保留需期限、撤销需回执号（§5.5.4 三条硬规则）。 */
    /** F10：撤销报备前真实统计未结事项；未装配查询服务时保持既有校验（单测/旧部署）。 */
    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private org.springframework.beans.factory.ObjectProvider<com.pay.milipay.contracts.reverse.ReverseQueryApi>
            reverseQueryApiProvider;

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private org.springframework.beans.factory.ObjectProvider<com.pay.milipay.contracts.settle.SettleApi>
            settleGateApiProvider;

    /**
     * S09：撤销报备审批单闭环（创建→审批→执行→markExecuted 防重放）。
     *
     * <p>两段式：未携带审批单号时现场创建审批单（DRAFT，ref_no=作业单 opNo）并拒绝推进，
     * 拒绝文案带审批单号，审批通过后携带审批单号重新推进 ⑤；带单号时与 approval_order
     * 交叉验证（存在 + APPROVED + biz_type=DEACTIVATE_REVOKE + ref_no=本次作业单）。</p>
     */
    private void assertRevokeApproval(DeactivateOrderPO po, ReportDecision report) {
        com.pay.milipay.contracts.govern.ApprovalApi api = approvalApiProvider == null
                ? null : approvalApiProvider.getIfAvailable();
        if (api == null) {
            throw new BizException(CommonErrorCode.DEPENDENCY_UNAVAILABLE, "审批服务未装配，撤销报备拒绝");
        }
        if (isBlank(report.approvalNo())) {
            // 两段式幂等去重（39 号清单遗留 5）：已有未决审批单直接复用单号提示，不重复建 DRAFT
            String pending = api.findPendingByRef("DEACTIVATE_REVOKE", po.opNo);
            if (pending != null && !pending.isBlank()) {
                throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION,
                        "该作业单已有未决撤销报备审批单 " + pending + "（绑定作业单 " + po.opNo + "），"
                                + "审批通过后携带审批单号重新推进，勿重复发起");
            }
            String approvalNo = api.createApproval(
                    new com.pay.milipay.contracts.govern.ApprovalApi.CreateCommand(
                            "DEACTIVATE_REVOKE", po.opNo, po.tenantId, null,
                            blankToDefault(po.submitter, "system"), List.of("ADMIN"),
                            "撤销报备（作业单 " + po.opNo + "）",
                            "撤销报备须资金确认：作业单 " + po.opNo + "，号源 "
                                    + nullToEmpty(report.sourceNo())));
            throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION,
                    "撤销报备审批单已创建 " + approvalNo + "（绑定作业单 " + po.opNo + "），"
                            + "审批通过后携带审批单号重新推进");
        }
        api.assertApproved("DEACTIVATE_REVOKE", po.opNo, report.approvalNo());
    }

    /** S09：作业单推进成功后把已验证的撤销报备审批单置 EXECUTED（防重放）；失败只留痕不回退阶段。 */
    private void markRevokeApprovalsExecuted(List<ReportDecision> reports) {
        if (reports == null) {
            return;
        }
        com.pay.milipay.contracts.govern.ApprovalApi api = approvalApiProvider == null
                ? null : approvalApiProvider.getIfAvailable();
        for (ReportDecision report : reports) {
            if (api == null || report == null || !"REVOKE".equalsIgnoreCase(report.decision())
                    || isBlank(report.approvalNo())) {
                continue;
            }
            try {
                api.markExecuted(report.approvalNo());
            } catch (RuntimeException e) {
                log.error("撤销报备审批单执行状态回写失败 approvalNo={}", report.approvalNo(), e);
            }
        }
    }

    private void assertReportsComplete(DeactivateOrderPO po, List<ReportDecision> reports) {
        boolean spLevel = "SP".equals(po.subjectType);
        if (spLevel && (reports == null || reports.isEmpty())) {
            // 服务商级停用不能只写"保留/撤销"一行，必须逐号源登记
            throw new BizException(CommonErrorCode.PARAM_MISSING,
                    "服务商停用必须逐号源填写报备去留清单");
        }
        if (reports == null) {
            return;
        }
        for (ReportDecision report : reports) {
            if (report == null) {
                continue;
            }
            String decision = report.decision() == null ? "" : report.decision().toUpperCase();
            if (!List.of("KEEP", "REVOKE").contains(decision)) {
                throw new BizException(CommonErrorCode.PARAM_MISSING,
                        "报备决定只能是 KEEP / REVOKE: " + report.decision());
            }
            if ("KEEP".equals(decision) && report.deadline() == null) {
                throw new BizException(CommonErrorCode.PARAM_MISSING,
                        "保留报备必须填写保留到期日（90 天为下限）");
            }
            if ("REVOKE".equals(decision)) {
                if (isBlank(report.channelReceiptNo())) {
                    throw new BizException(CommonErrorCode.PARAM_MISSING,
                            "撤销报备必须填写渠道侧回执号（撤销不可逆、须留痕）");
                }
                // S09：撤销报备改走审批单闭环——未带审批单号先创建（绑定作业单 opNo），
                // 带单号则与 approval_order 交叉验证（存在 + APPROVED + biz_type/ref_no 绑定）；
                // 审批服务未装配保持 fail-closed（与既有口径一致）。
                assertRevokeApproval(po, report);
                assertUnsettledCleared(po);
            }
        }
    }

    /**
     * 撤销报备前的真实资金确认（F10）：未结退款/争议/分账/分润/财务任一非 0 即拒绝。
     * 查询服务未装配时保持既有校验（单测/旧部署）。
     */
    private void assertUnsettledCleared(DeactivateOrderPO po) {
        com.pay.milipay.contracts.reverse.ReverseQueryApi reverse = reverseQueryApiProvider == null
                ? null : reverseQueryApiProvider.getIfAvailable();
        com.pay.milipay.contracts.settle.SettleApi settle = settleGateApiProvider == null
                ? null : settleGateApiProvider.getIfAvailable();
        if (reverse == null && settle == null) {
            return;
        }
        String tenant = po.tenantId;
        String mch = ("MCH".equals(po.subjectType) || "DM".equals(po.subjectType))
                ? po.subjectNo : null;
        long refunds = reverse == null ? 0L : reverse.countUnsettledRefunds(tenant, mch);
        long disputes = reverse == null ? 0L : reverse.countOpenDisputes(tenant, mch);
        long splits = settle == null ? 0L : settle.countUnsettledSplits(tenant, mch);
        long profits = settle == null ? 0L : settle.countUnpaidProfit(tenant, mch);
        long finance = settle == null ? 0L : settle.countUnsettledFinance(tenant, mch);
        if (refunds + disputes + splits + profits + finance > 0) {
            throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION,
                    "撤销报备前必须清零未结事项：退款 " + refunds + "、争议 " + disputes
                            + "、分账 " + splits + "、分润 " + profits + "、财务 " + finance);
        }
    }

    private void assertNoActiveOrder(SubjectType subjectType, String tenantId, String subjectNo) {
        long active = orderRepository.selectCount(new Query<DeactivateOrderPO>()
                .eq("subject_type", subjectType.name())
                .eq("tenant_id", tenantId)
                .eq("subject_no", subjectNo)
                .in("status", List.of("DRAFT", "IN_PROGRESS", "PENDING_APPROVAL")));
        if (active > 0) {
            throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION,
                    "该主体已有进行中的停用作业单，不能重复发起");
        }
    }

    /**
     * 注销六闸（P0-14）。闸门 API 未装配也拒绝——没有闸门不等于没有未结事项。
     */
    private void assertCancellationGates(DeactivateOrderPO po) {
        CancellationGateApi api = cancellationGateApiProvider == null
                ? null : cancellationGateApiProvider.getIfAvailable();
        if (api == null) {
            throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION,
                    "注销闸门服务未装配，禁止注销");
        }
        CancellationGateApi.Verdict verdict = api.evaluate(po.subjectType, po.tenantId, po.subjectNo);
        if (verdict == null || !verdict.allowed()) {
            throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION,
                    verdict == null ? "注销六闸求值失败" : verdict.summary());
        }
    }

    /**
     * 服务商归属校验（P0-21）：商户必须存在，且 sp_no 等于当前服务商租户号。
     * 不存在与不归属返回同一错误码，避免跨服务商探测商户是否存在。
     */
    private void assertMerchantOwnedBy(String tenantId, String mchNo, String spTenantId) {
        MchProfilePO mch = isBlank(tenantId) || isBlank(mchNo) ? null
                : mchProfileRepository.selectOne(new Query<MchProfilePO>()
                        .eq("tenant_id", tenantId).eq("mch_no", mchNo).last("LIMIT 1"));
        // F06：归属判定抽到 MerchantOwnershipPolicy，供费率自助调价等入口复用。
        com.pay.milipay.merchant.domain.policy.MerchantOwnershipPolicy.requireOwned(
                mch, tenantId, mchNo, spTenantId);
    }

    /** 直连停用前置：合单能力必须已关闭（§7.1.4 验收要点 4）。 */
    private void assertCombineClosed(String tenantId, String mchNo) {
        DirectProfilePO direct = directProfileRepository.selectOne(new Query<DirectProfilePO>()
                .eq("tenant_id", tenantId).eq("mch_no", mchNo).last("LIMIT 1"));
        if (direct == null) {
            return;
        }
        if (direct.combinePayEnabled != null && direct.combinePayEnabled == 1) {
            throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION,
                    "直连商户合单能力仍开启，必须先生效关合单并处理在途合单");
        }
    }

    /** 审批通过后改主体状态：这是唯一合法写 status 的位置。 */
    private void applySubjectStatus(DeactivateOrderPO po) {
        String subjectType = po.subjectType;
        if ("MCH".equals(subjectType) || "DM".equals(subjectType)) {
            MchProfilePO mch = mchProfileRepository.selectOne(new Query<MchProfilePO>()
                    .eq("tenant_id", po.tenantId).eq("mch_no", po.subjectNo).last("LIMIT 1"));
            if (mch == null) {
                throw new BizException(CommonErrorCode.RESOURCE_NOT_FOUND, "商户不存在");
            }
            if ("CANCEL".equals(po.deactivateType)) {
                // P0-14：注销必须先过六闸，闸门不准就不改状态
                assertCancellationGates(po);
                mch.status = "CLEARED";
                mch.canceledAt = LocalDateTime.now();
            } else {
                mch.status = "SUSPENDED";
            }
            mchProfileRepository.update(mch, new Update<MchProfilePO>()
                    .eq("id", mch.id).eq("tenant_id", mch.tenantId));
        } else if ("SP".equals(subjectType)) {
            // F08：服务商停用/清退必须真正写状态，并停用其名下账号。
            if (spProfileRepository == null) {
                log.warn("sp_profile repository unavailable, skip SP status write spNo={}", po.subjectNo);
                return;
            }
            com.pay.milipay.merchant.repository.model.SpProfilePO sp =
                    spProfileRepository.selectOne(
                    new Query<com.pay.milipay.merchant.repository.model.SpProfilePO>()
                            .eq("tenant_id", po.tenantId).eq("sp_no", po.subjectNo).last("LIMIT 1"));
            if (sp == null) {
                throw new BizException(CommonErrorCode.RESOURCE_NOT_FOUND, "服务商不存在");
            }
            boolean clear = "CLEAR".equals(po.deactivateType) || "CANCEL".equals(po.deactivateType);
            sp.status = clear ? "CLEARED" : "DISABLED";
            sp.updatedAt = LocalDateTime.now();
            sp.updatedBy = po.approver;
            spProfileRepository.update(sp, new Update<com.pay.milipay.merchant.repository.model.SpProfilePO>()
                    .eq("id", sp.id).eq("tenant_id", sp.tenantId));
            com.pay.milipay.contracts.identity.IdentityApi identity = identityApiProvider == null
                    ? null : identityApiProvider.getIfAvailable();
            // §5.5.3：服务商「停用」时账号仍可用（自己履约退款/对账），租户状态负责只读；
            // 只有清退/注销（账号已无履约责任、由平台财务承接）才停用账号。
            if (identity != null && clear) {
                identity.disableOwnerAccounts(po.tenantId, "SP", po.subjectNo,
                        "SP_" + sp.status, po.approver);
            }
            log.info("service provider deactivated spNo={} tenant={} type={} status={}",
                    po.subjectNo, po.tenantId, po.deactivateType, sp.status);
        } else {
            // P1-18：租户级停用审批通过必须触发租户状态机（§14.0），
            // 不再只打日志留下"作业单完成、租户未停用"的假完成。
            // 状态机迁移失败时异常上抛，作业单不置 COMPLETED（保持可重试）。
            applyTenantLifecycle(po);
            log.info("tenant deactivation approved tenant={} type={}", po.subjectNo, po.deactivateType);
        }
    }

    /**
     * 租户级停用：按 deactivateType 映射六态机目标态并委托治理域迁移。
     *
     * <p>映射（不发明新状态值）：SUSPEND（停用档）→ FROZEN；CLEAR / CANCEL（清退/注销）→ CLOSED。
     * 生命周期契约未装配同样拒绝（fail-closed）——没有状态机就不允许完成租户级停用。</p>
     */
    private void applyTenantLifecycle(DeactivateOrderPO po) {
        com.pay.milipay.contracts.govern.TenantLifecycleApi lifecycle = tenantLifecycleApiProvider == null
                ? null : tenantLifecycleApiProvider.getIfAvailable();
        if (lifecycle == null) {
            throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION,
                    "租户生命周期服务未装配，禁止租户级停用");
        }
        String target = switch (po.deactivateType == null ? "" : po.deactivateType) {
            case "SUSPEND" -> "FROZEN";
            case "CLEAR", "CANCEL" -> "CLOSED";
            default -> throw new BizException(CommonErrorCode.PARAM_MISSING,
                    "未知停用类型: " + po.deactivateType);
        };
        String tenantId = isBlank(po.subjectNo) ? po.tenantId : po.subjectNo;
        String remark = !isBlank(po.reason) ? po.reason
                : (isBlank(po.reasonCode) ? ("停用类型 " + po.deactivateType + "，作业单 " + po.opNo)
                    : ("原因码 " + po.reasonCode + "，作业单 " + po.opNo));
        lifecycle.transitionTo(tenantId, target, remark);
    }

    // ===== 序列化（简化：用 JSON 字符串；字段名与文档一致） =====

    private static String serializeInflight(List<InFlightItem> items) {
        if (items == null) {
            return null;
        }
        StringBuilder builder = new StringBuilder("[");
        for (int i = 0; i < items.size(); i++) {
            InFlightItem item = items.get(i);
            if (item == null) {
                continue;
            }
            if (builder.length() > 1) {
                builder.append(',');
            }
            builder.append("{\"bizType\":\"").append(nullToEmpty(item.bizType()))
                    .append("\",\"bizNo\":\"").append(nullToEmpty(item.bizNo()))
                    .append("\",\"amountFen\":").append(item.amountFen())
                    .append(",\"ageDays\":").append(item.ageDays())
                    .append(",\"owner\":\"").append(nullToEmpty(item.owner()))
                    .append("\",\"status\":\"").append(nullToEmpty(item.status())).append("\"}");
        }
        return builder.append(']').toString();
    }

    private static String serializeDeclaration(Declaration declaration) {
        if (declaration == null) {
            return null;
        }
        return "{\"bizType\":\"" + nullToEmpty(declaration.bizType())
                + "\",\"bizNo\":\"" + nullToEmpty(declaration.bizNo())
                + "\",\"declaredStatus\":\"" + nullToEmpty(declaration.declaredStatus())
                + "\",\"channelEvidence\":\"" + nullToEmpty(declaration.channelEvidence())
                + "\",\"approver\":\"" + nullToEmpty(declaration.approver())
                + "\",\"reviewer\":\"" + nullToEmpty(declaration.reviewer()) + "\"}";
    }

    private static String serializeHolder(Holder holder) {
        if (holder == null) {
            return null;
        }
        return "{\"refund\":\"" + nullToEmpty(holder.refundHolder())
                + "\",\"recon\":\"" + nullToEmpty(holder.reconHolder())
                + "\",\"settle\":\"" + nullToEmpty(holder.settleHolder())
                + "\",\"profit\":\"" + nullToEmpty(holder.profitHolder()) + "\"}";
    }

    private static String serializeReports(List<ReportDecision> reports) {
        if (reports == null) {
            return null;
        }
        StringBuilder builder = new StringBuilder("[");
        for (ReportDecision report : reports) {
            if (report == null) {
                continue;
            }
            if (builder.length() > 1) {
                builder.append(',');
            }
            builder.append("{\"sourceNo\":\"").append(nullToEmpty(report.sourceNo()))
                    .append("\",\"decision\":\"").append(nullToEmpty(report.decision()))
                    .append("\",\"channelReceiptNo\":\"").append(nullToEmpty(report.channelReceiptNo()))
                    .append("\",\"approvalNo\":\"").append(nullToEmpty(report.approvalNo()))
                    .append("\",\"remark\":\"").append(nullToEmpty(report.remark())).append("\"}");
        }
        return builder.append(']').toString();
    }

    private void saveItems(DeactivateOrderPO po, List<ReportDecision> reports) {
        if (reports == null) {
            return;
        }
        for (ReportDecision report : reports) {
            if (report == null) {
                continue;
            }
            DeactivateOrderItemPO item = new DeactivateOrderItemPO();
            LocalDateTime now = LocalDateTime.now();
            item.version = 0;
            item.createdAt = now;
            item.updatedAt = now;
            item.createdBy = po.submitter;
            item.opNo = po.opNo;
            item.tenantId = po.tenantId;
            item.sourceNo = report.sourceNo();
            item.channelCode = null;
            item.inflightCount = 0;
            item.inflightAmount = 0L;
            item.unsettledRefund = 0L;
            item.unsettledSplit = 0L;
            item.openDispute = 0;
            item.reportDecision = report.decision();
            item.reportDeadline = report.deadline();
            item.reportRevokeAt = "REVOKE".equalsIgnoreCase(report.decision())
                    ? LocalDateTime.now() : null;
            item.approver = report.approver();
            item.approvalNo = report.approvalNo();
            item.channelReceiptNo = report.channelReceiptNo();
            item.remark = report.remark();
            itemRepository.insert(item);
        }
    }

    // ===== 映射 =====

    private OrderView toView(DeactivateOrderPO po) {
        return new OrderView(po.opNo, po.subjectType, po.deactivateType, po.tenantId, po.subjectNo,
                po.stage == null ? 1 : po.stage, po.status, po.reasonCode, po.submitter,
                po.approver, po.reviewer, po.frozenAt,
                po.inflightOwnerOk != null && po.inflightOwnerOk == 1,
                po.combineClosed != null && po.combineClosed == 1,
                po.settlementCleared != null && po.settlementCleared == 1, po.approvalNo);
    }

    private ItemView toItemView(DeactivateOrderItemPO po) {
        return new ItemView(po.sourceNo, po.channelCode, po.channelMchNo,
                po.inflightCount == null ? 0 : po.inflightCount,
                po.inflightAmount == null ? 0L : po.inflightAmount,
                po.unsettledRefund == null ? 0L : po.unsettledRefund,
                po.unsettledSplit == null ? 0L : po.unsettledSplit,
                po.openDispute == null ? 0 : po.openDispute,
                po.reportDecision, po.reportDeadline, po.channelReceiptNo, po.holder);
    }

    private DeactivateOrderPO require(String opNo) {
        if (isBlank(opNo)) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        DeactivateOrderPO po = orderRepository.selectOne(
                new Query<DeactivateOrderPO>().eq("op_no", opNo).last("LIMIT 1"));
        if (po == null) {
            throw new BizException(CommonErrorCode.RESOURCE_NOT_FOUND, "作业单不存在: " + opNo);
        }
        return po;
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }

    private static String blankToDefault(String value, String fallback) {
        return isBlank(value) ? fallback : value;
    }

    private static String nullToEmpty(String value) {
        return value == null ? "" : value;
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
                tenantId, blankToDefault(operator, "system"), "DEACTIVATE", action, targetRef,
                null, summary, com.pay.milipay.common.trace.TraceContext.traceId()));
    }
}
