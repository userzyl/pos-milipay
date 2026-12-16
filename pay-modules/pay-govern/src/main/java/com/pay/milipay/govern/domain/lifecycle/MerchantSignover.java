package com.pay.milipay.govern.domain.lifecycle;

import com.pay.milipay.common.error.BizException;
import com.pay.milipay.common.error.CommonErrorCode;
import java.util.ArrayList;
import java.util.List;

/**
 * §5.5.9（第 1709–1718 行）商户转签与服务商退出承接。
 *
 * <p><b>转签不是迁移</b>（第 1711 行）：§4.8 规定"迁移只在同一服务商内部"，
 * 所以服务商清退前置条件统一写成"商户已全部完成转签承接或注销"。</p>
 *
 * <p>六条规则：
 * <ol>
 *   <li>三方确认：原服务商、商户、新服务商书面确认；原服务商拒须留理由并进争议流程</li>
 *   <li>重新进件：新服务商重新尽调/进件/报备，生成新子商户号；<b>不得复用原号源或子商户号</b></li>
 *   <li>历史不变：历史交易/结算/分润/对账按原归属快照，债权归原服务商</li>
 *   <li>在途归属：<b>文档标注"待业务确认"</b>——本类不做硬校验，只落备注</li>
 *   <li>转签完成前：原服务商不得清退；商户不得"两边都挂"或"两边都不管"</li>
 *   <li>主体注销/失联：平台可强制转签；无法转签可注销；应付款走提存或挂账</li>
 * </ol></p>
 */
public final class MerchantSignover {

    /** 第 4 条在途归属的文档状态（第 1716 行"待业务确认"）。 */
    public static final String IN_FLIGHT_OWNER_PENDING_CONFIRM =
            "§5.5.9 第4条：在途归属待业务确认，本系统按『原服务商继续履约』落库";

    private MerchantSignover() {
    }

    /** 三方确认主体。 */
    public enum Party {
        ORIGIN_SP("原服务商"),
        MERCHANT("商户"),
        NEW_SP("新服务商");

        private final String label;

        Party(String label) {
            this.label = label;
        }

        public String label() {
            return label;
        }
    }

    /**
     * 三方确认状态。
     *
     * @param party      主体
     * @param confirmed  是否已书面确认
     * @param rejectNote 拒绝理由（原服务商拒绝时必填，进争议流程）
     */
    public record Confirmation(Party party, boolean confirmed, String rejectNote) {
    }

    /**
     * 转签申请。
     *
     * @param tenantId    原租户
     * @param mchNo       商户号
     * @param originSpNo  原服务商号
     * @param newSpNo     新服务商号（必须与原服务商不同）
     * @param newSourceNo 新号源（必须新生成，不复用）
     * @param newSubMchNo 新子商户号（必须新生成，不复用）
     * @param confirmations 三方确认
     * @param inFlightOwner 在途归属约定（可空，落备注）
     * @param force        是否强制转签（仅原主体注销/失联时允许）
     */
    public record Request(String tenantId, String mchNo, String originSpNo, String newSpNo,
                          String newSourceNo, String newSubMchNo,
                          List<Confirmation> confirmations, String inFlightOwner, boolean force) {
    }

    /**
     * 校验转签申请（第 1713–1718 行）。
     *
     * @throws BizException 违反任一硬规则
     */
    public static void validate(Request request) {
        if (request == null) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        requireText(request.tenantId(), "租户");
        requireText(request.mchNo(), "商户号");
        requireText(request.originSpNo(), "原服务商号");
        requireText(request.newSpNo(), "新服务商号");

        // 规则 1：新服务商必须与原服务商不同（转签不是原地改归属，第 1717 行）
        if (request.originSpNo().equals(request.newSpNo())) {
            throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION,
                    "新服务商不得与原服务商相同；平台不得原地改归属标识（§5.5.9 第5条）");
        }

        // 规则 2：必须生成新号源与新子商户号（第 1714 行）
        requireText(request.newSourceNo(), "新号源号（不得复用原服务商号源）");
        requireText(request.newSubMchNo(), "新子商户号（不得复用原子商户号）");

        // 规则 1 后半：先判"拒绝是否留理由"——拒绝本身是合法业务结果（进争议流程），
        // 但必须留理由；留了理由就不该再按"缺确认"报错，否则用户看不到真正原因。
        if (request.confirmations() != null) {
            for (Confirmation confirmation : request.confirmations()) {
                if (confirmation == null || confirmation.confirmed()) {
                    continue;
                }
                if (confirmation.rejectNote() == null || confirmation.rejectNote().isBlank()) {
                    throw new BizException(CommonErrorCode.PARAM_MISSING,
                            confirmation.party().label() + " 拒绝转签必须填写理由并进入争议流程");
                }
            }
        }

        // 规则 1：三方确认；强制转签（原主体注销/失联）可豁免
        if (!request.force()) {
            List<String> missing = new ArrayList<>();
            for (Party party : Party.values()) {
                boolean ok = request.confirmations() != null && request.confirmations().stream()
                        .anyMatch(c -> c != null && c.party() == party && c.confirmed());
                if (!ok) {
                    missing.add(party.label());
                }
            }
            if (!missing.isEmpty()) {
                throw new BizException(CommonErrorCode.PARAM_MISSING,
                        "转签必须三方书面确认，缺少: " + missing);
            }
        }
    }

    /**
     * 归一化在途归属备注（第 4 条待业务确认）。
     *
     * <p>不把这条做成硬校验：文档自己挂着"待业务确认"，代码若强判"必须归原服务商"
     * 就是替业务拍板。这里只保证备注里能看出这个约定来自哪一条。</p>
     */
    public static String inFlightOwnerNote(String agreedOwner) {
        if (agreedOwner == null || agreedOwner.isBlank()) {
            return IN_FLIGHT_OWNER_PENDING_CONFIRM;
        }
        return agreedOwner + "；" + IN_FLIGHT_OWNER_PENDING_CONFIRM;
    }

    /**
     * 规则 5：转签完成前，原服务商不得被清退。
     *
     * @param signoverCompleted 转签是否已完成
     * @param hasUnfinishedMerchant 是否还有未完成转签/注销的商户
     */
    public static void assertServiceProviderClearanceAllowed(boolean signoverCompleted,
                                                             boolean hasUnfinishedMerchant) {
        if (hasUnfinishedMerchant && !signoverCompleted) {
            throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION,
                    "服务商清退前必须完成全部商户转签承接或注销（§5.5.9 第5条）");
        }
    }

    /**
     * 规则 6：原服务商主体注销/失联时允许强制转签；无法转签的商户可注销。
     */
    public static boolean forceAllowed(boolean originSpDeregistered, boolean originSpUnreachable) {
        return originSpDeregistered || originSpUnreachable;
    }

    private static void requireText(String value, String label) {
        if (value == null || value.isBlank()) {
            throw new BizException(CommonErrorCode.PARAM_MISSING, label + " 必填");
        }
    }
}
