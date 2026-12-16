package com.pay.milipay.settle.service;

import com.pay.milipay.settle.repository.model.SplitReceiverPO;
import java.util.List;

/**
 * 分账接收方建档/授权/准入管理（V105 / §10.2）。
 *
 * <p>准入口径：企业接收方须营业执照 + 对公账户 + 户名一致；个人接收方须身份证实名 +
 * 本人银行卡 + 人脸核身 + 代扣代缴类型（无法完成代扣的不得开通）；上限三来源取最小值，
 * 商户授权为空即 0，不得用渠道上限兜底。敏感证件号掩码落库。</p>
 */
public interface SplitReceiverManageService {

    /** 建档（默认 auth_status=PENDING，未授权不得分账）。 */
    SplitReceiverPO create(CreateCommand command);

    /** 授权状态变更：AUTHORIZED（授权）/REVOKED（撤销）；AUTHORIZED 状态下变更授权协议须重新授权。 */
    SplitReceiverPO updateAuth(String tenantId, String receiverNo, String authStatus, String authRef, String updatedBy);

    /** 列表查询（tenantId 为空时平台跨租户列表，仅管理端）。 */
    List<SplitReceiverPO> list(String tenantId);

    /** 建档命令；证件号/银行卡原文仅在命令中传递，落库前掩码。 */
    record CreateCommand(String tenantId, String receiverNo, String receiverType, String merchantNo,
                         String receiverName, String businessLicenseNo, String corporateAccountNo,
                         String idCardNo, String bankCardNo, Boolean faceVerified,
                         String taxWithholdType, String taxWithholdBy, Long annualCapFen,
                         Integer channelCapBp, Integer merchantCapBp, Integer riskCapBp,
                         String authRef, String createdBy) {
    }
}
