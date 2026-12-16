package com.pay.milipay.merchant.service;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 主体停用作业链（§5.5 / B-01 / AUD-18）。
 *
 * <p><b>六步固定顺序，不可调换</b>（§5.5.1）：
 * ① 冻结入口 → ② 现存在途作业 → ③ 未收敛兜底（强制终态申报）→ ④ 义务承接人指定
 * → ⑤ 报备去留处置 → ⑥ 租户侧新业务只读。</p>
 *
 * <p>与 §4.5 号源停用的唯一差异：<b>主体停用不等在途清零</b>，但必须"每笔有归属人"且
 * 未收敛的必须有强制终态申报。以清零为前置会让停用被一笔永久未知卡死。</p>
 *
 * <p>四条硬规则：
 * <ol>
 *   <li>禁止裸改 status：停用只经作业单，审批通过后才改主体状态；</li>
 *   <li>强制终态申报<b>双人</b>：申报人提供渠道证据，复核人独立核对，系统永不自动判成败；</li>
 *   <li>报备撤销<b>不可逆</b>：保留期内不撤销；撤销前必须有资金确认 + 回执号；</li>
 *   <li>服务商停用对名下商户<b>级联生效</b>：下单校验与路由都以服务商状态为准。</li>
 * </ol></p>
 */
public interface DeactivationService {

    /** 主体类型。 */
    enum SubjectType { SP, MCH, DM, TENANT }

    /** 停用类型：停用 / 清退 / 注销（闸门严格度不同）。 */
    enum DeactivateType { SUSPEND, CLEAR, CANCEL }

    /** 六步阶段。 */
    enum Stage {
        FREEZE_ENTRY(1), IN_FLIGHT(2), DECLARATION(3),
        HOLDER(4), REPORT_DISPOSITION(5), READONLY(6);

        private final int order;

        Stage(int order) {
            this.order = order;
        }

        public int order() {
            return order;
        }

        /** 按 1–6 取阶段；越界抛 IllegalArgumentException。 */
        public static Stage of(int order) {
            for (Stage stage : values()) {
                if (stage.order == order) {
                    return stage;
                }
            }
            throw new IllegalArgumentException("非法阶段: " + order);
        }
    }

    /** 在途清单条目：每笔必须有归属人，否则不允许进入 ③。 */
    record InFlightItem(String bizType, String bizNo, long amountFen, int ageDays,
                        String owner, String status) {
    }

    /** 强制终态申报（③）：必须带渠道证据与双人。 */
    record Declaration(String bizType, String bizNo, String declaredStatus,
                       String channelEvidence, String approver, String reviewer) {
    }

    /** 义务承接岗位（④）：四项缺一不许进入 ⑤。 */
    record Holder(String refundHolder, String reconHolder, String settleHolder,
                  String profitHolder) {
    }

    /** 报备去留（⑤）：逐号源，保留需期限，撤销需回执与资金确认。 */
    record ReportDecision(String sourceNo, String decision, LocalDateTime deadline,
                          String channelReceiptNo, String approver, String approvalNo,
                          String remark) {
    }

    /** 作业单视图。 */
    record OrderView(String opNo, String subjectType, String deactivateType, String tenantId,
                     String subjectNo, int stage, String status, String reasonCode,
                     String submitter, String approver, String reviewer,
                     LocalDateTime frozenAt, boolean inflightOwnerOk, boolean combineClosed,
                     boolean settlementCleared, String approvalNo) {
    }

    /** 作业单条目视图（逐号源）。 */
    record ItemView(String sourceNo, String channelCode, String channelMchNo, int inflightCount,
                    long inflightAmount, long unsettledRefund, long unsettledSplit,
                    int openDispute, String reportDecision, LocalDateTime reportDeadline,
                    String channelReceiptNo, String holder) {
    }

    /** 发起停用。 */
    record OpenCommand(SubjectType subjectType, DeactivateType deactivateType, String tenantId,
                       String subjectNo, String reasonCode, String reason, String submitter,
                       String applicantRole, String approvalNo) {
    }

    /** 推进到下一阶段。 */
    record AdvanceCommand(String opNo, Stage toStage, List<InFlightItem> inFlight,
                          Declaration declaration, Holder holder,
                          List<ReportDecision> reports, String operator) {
    }

    OrderView open(OpenCommand command);

    /**
     * 服务商侧发起商户停用：在 open 前校验商户归属（P0-21）。
     *
     * <p>校验放在服务层而不是 Controller：Controller 不得依赖 Repository（F10 §12.1 #2）。
     * 商户不存在或不属于该服务商一律 NO_PERMISSION，避免跨服务商探测商户是否存在。</p>
     *
     * @param command   停用指令（subjectType 必须为 MCH）
     * @param spTenantId 当前服务商租户号（登录态 claims.tenantId）
     */
    OrderView openForServiceProvider(OpenCommand command, String spTenantId);

    /** 推进阶段：校验前置阶段全部达成，否则拒绝并说明缺什么。 */
    OrderView advance(AdvanceCommand command);

    /** 审批：通过才改主体状态；驳回则整体回滚作业单。 */
    OrderView approve(String opNo, String approver, boolean approved, String remark);

    OrderView detail(String opNo);

    List<ItemView> items(String opNo);

    List<OrderView> list(String tenantId, String subjectType, String subjectNo, String status);

    /** 只读白名单：⑥ 之后允许的既有履约写操作（退款/对账/在途处理）。 */
    static boolean readonlyAllowlisted(String module, String action) {
        if (module == null || action == null) {
            return false;
        }
        String normalizedModule = module.trim().toUpperCase();
        String normalizedAction = action.trim().toUpperCase();
        if ("REFUND".equals(normalizedModule)) {
            return true;
        }
        if ("RECON".equals(normalizedModule)) {
            return "HANDLE".equals(normalizedAction) || "IMPORT".equals(normalizedAction);
        }
        return "TRADE".equals(normalizedModule)
                && ("QUERY".equals(normalizedAction) || "CLOSE".equals(normalizedAction)
                    || "DISPOSE".equals(normalizedAction));
    }
}
