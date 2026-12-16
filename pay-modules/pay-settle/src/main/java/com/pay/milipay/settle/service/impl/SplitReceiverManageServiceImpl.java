package com.pay.milipay.settle.service.impl;

import com.pay.milipay.common.error.BizException;
import com.pay.milipay.common.error.CommonErrorCode;
import com.pay.milipay.settle.repository.Query;
import com.pay.milipay.settle.repository.SplitReceiverRepository;
import com.pay.milipay.settle.repository.Update;
import com.pay.milipay.settle.repository.model.SplitReceiverPO;
import com.pay.milipay.settle.service.SplitReceiverManageService;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

/**
 * 分账接收方管理实现（V105 / §10.2）：准入校验、三来源上限取最小（授权为空即 0）、
 * 授权状态机 PENDING → AUTHORIZED → REVOKED、敏感证件号掩码落库。
 */
@Service
@ConditionalOnProperty(prefix = "pay.settle", name = "enabled", havingValue = "true")
public class SplitReceiverManageServiceImpl implements SplitReceiverManageService {

    static final String TYPE_PERSON = "PERSON";
    static final String TYPE_MERCHANT = "MERCHANT";
    static final String TYPE_PLATFORM = "PLATFORM";
    static final String TAX_LABOR = "LABOR";
    static final String TAX_BUSINESS = "BUSINESS";
    private static final Set<String> TYPES = Set.of(TYPE_PERSON, TYPE_MERCHANT, TYPE_PLATFORM);
    private static final Set<String> TAX_TYPES = Set.of(TAX_LABOR, TAX_BUSINESS);
    private static final int DEFAULT_CHANNEL_CAP_BP = 3000;

    private final SplitReceiverRepository receiverMapper;

    public SplitReceiverManageServiceImpl(SplitReceiverRepository receiverMapper) {
        this.receiverMapper = receiverMapper;
    }

    @Override
    public SplitReceiverPO create(CreateCommand cmd) {
        if (cmd == null || cmd.tenantId() == null || cmd.tenantId().isBlank()) {
            throw new BizException(CommonErrorCode.PARAM_MISSING, "建档缺少租户");
        }
        if (cmd.receiverType() == null || !TYPES.contains(cmd.receiverType())) {
            throw new BizException(CommonErrorCode.PARAM_MISSING,
                    "接收方类型必须为 MERCHANT / PERSON / PLATFORM");
        }
        switch (cmd.receiverType()) {
            case TYPE_MERCHANT -> requireMerchantGate(cmd);
            case TYPE_PERSON -> requirePersonalGate(cmd);
            default -> { /* PLATFORM 平台自身，无额外准入 */ }
        }
        SplitReceiverPO po = new SplitReceiverPO();
        po.tenantId = cmd.tenantId();
        po.receiverNo = cmd.receiverNo() == null || cmd.receiverNo().isBlank()
                ? "SR" + System.currentTimeMillis() + UUID.randomUUID().toString().substring(0, 4)
                : cmd.receiverNo();
        if (receiverMapper.selectOne(new Query<SplitReceiverPO>().eq("receiver_no", po.receiverNo).last("LIMIT 1")) != null) {
            throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION, "接收方号已存在: " + po.receiverNo);
        }
        po.merchantNo = cmd.merchantNo();
        po.receiverType = cmd.receiverType();
        po.receiverName = cmd.receiverName();
        po.status = "ACTIVE";
        po.reviewStatus = "PENDING";
        po.authStatus = "PENDING";
        po.authRef = cmd.authRef();
        if (TYPE_MERCHANT.equals(cmd.receiverType())) {
            po.businessLicenseNo = cmd.businessLicenseNo();
            po.corporateAccountNoMask = mask(cmd.corporateAccountNo());
        }
        if (TYPE_PERSON.equals(cmd.receiverType())) {
            po.idCardNoMask = mask(cmd.idCardNo());
            po.bankCardNoMask = mask(cmd.bankCardNo());
            po.faceVerified = Boolean.TRUE.equals(cmd.faceVerified()) ? 1 : 0;
            po.taxWithholdType = cmd.taxWithholdType();
            po.taxWithholdBy = cmd.taxWithholdBy();
            po.annualCapFen = cmd.annualCapFen();
            po.yearSplitTotalFen = 0L;
        }
        po.channelCapBp = cmd.channelCapBp() == null ? DEFAULT_CHANNEL_CAP_BP : cmd.channelCapBp();
        // §10.2：授权为空即 0，不得用渠道上限兜底。
        po.merchantCapBp = cmd.merchantCapBp();
        po.riskCapBp = cmd.riskCapBp();
        po.effectiveCapBp = effectiveCap(po.channelCapBp, po.merchantCapBp, po.riskCapBp);
        po.createdBy = cmd.createdBy() == null ? "SYSTEM" : cmd.createdBy();
        receiverMapper.insert(po);
        return po;
    }

    /** 企业门槛：营业执照 + 对公账户 + 户名一致（§10.2）。 */
    private void requireMerchantGate(CreateCommand cmd) {
        if (isBlank(cmd.receiverName()) || isBlank(cmd.businessLicenseNo()) || isBlank(cmd.corporateAccountNo())) {
            throw new BizException(CommonErrorCode.PARAM_MISSING,
                    "企业接收方必须提供户名、营业执照号与对公账户（§10.2）");
        }
    }

    /** 个人门槛：实名 + 本人银行卡 + 人脸核身 + 代扣代缴（无法完成代扣的不得开通，§10.2）。 */
    private void requirePersonalGate(CreateCommand cmd) {
        if (isBlank(cmd.receiverName()) || isBlank(cmd.idCardNo()) || isBlank(cmd.bankCardNo())) {
            throw new BizException(CommonErrorCode.PARAM_MISSING,
                    "个人接收方必须提供实名姓名、身份证号与本人银行卡（§10.2）");
        }
        if (!Boolean.TRUE.equals(cmd.faceVerified())) {
            throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION,
                    "个人接收方必须完成人脸核身（§10.2）");
        }
        if (cmd.taxWithholdType() == null || !TAX_TYPES.contains(cmd.taxWithholdType())) {
            throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION,
                    "个人接收方必须明确代扣代缴类型（LABOR=劳务报酬 / BUSINESS=经营所得），"
                            + "无法完成代扣的不得开通（§10.2）");
        }
    }

    /** 三来源取最小；商户授权为空即 0。 */
    public static int effectiveCap(Integer channelCapBp, Integer merchantCapBp, Integer riskCapBp) {
        int min = channelCapBp == null ? DEFAULT_CHANNEL_CAP_BP : channelCapBp;
        min = Math.min(min, merchantCapBp == null ? 0 : merchantCapBp);
        if (riskCapBp != null) {
            min = Math.min(min, riskCapBp);
        }
        return min;
    }

    @Override
    public SplitReceiverPO updateAuth(String tenantId, String receiverNo, String authStatus,
                                      String authRef, String updatedBy) {
        if (tenantId == null || tenantId.isBlank() || receiverNo == null || receiverNo.isBlank()) {
            throw new BizException(CommonErrorCode.PARAM_MISSING, "授权变更缺少租户或接收方号");
        }
        if (!"AUTHORIZED".equals(authStatus) && !"REVOKED".equals(authStatus)) {
            throw new BizException(CommonErrorCode.PARAM_MISSING, "授权状态只允许 AUTHORIZED / REVOKED");
        }
        SplitReceiverPO po = receiverMapper.selectOne(new Query<SplitReceiverPO>()
                .eq("tenant_id", tenantId).eq("receiver_no", receiverNo).last("LIMIT 1"));
        if (po == null) {
            throw new BizException(CommonErrorCode.RESOURCE_NOT_FOUND, "接收方不存在");
        }
        if ("AUTHORIZED".equals(authStatus)) {
            if ("AUTHORIZED".equals(po.authStatus)
                    && (authRef == null || authRef.isBlank() || authRef.equals(po.authRef))) {
                return po;
            }
            // 授权协议/账户变更：须重新授权（回到 PENDING），历史分账不追溯。
            if ("AUTHORIZED".equals(po.authStatus)) {
                po.authStatus = "PENDING";
            } else {
                po.authStatus = "AUTHORIZED";
            }
            po.authRef = authRef;
            if (po.authRef != null) {
                po.effectiveCapBp = effectiveCap(po.channelCapBp, po.merchantCapBp, po.riskCapBp);
            }
        } else {
            po.authStatus = "REVOKED";
            po.effectiveCapBp = 0;
        }
        po.updatedBy = updatedBy == null ? "SYSTEM" : updatedBy;
        receiverMapper.update(po, new Update<SplitReceiverPO>()
                .eq("id", po.id).eq("tenant_id", po.tenantId));
        return po;
    }

    @Override
    public List<SplitReceiverPO> list(String tenantId) {
        Query<SplitReceiverPO> q = new Query<SplitReceiverPO>().orderByDesc("id");
        if (tenantId != null && !tenantId.isBlank()) {
            q.eq("tenant_id", tenantId);
        }
        return receiverMapper.selectList(q);
    }

    /** 掩码：保留前 4 后 4，中间用 ****；长度不足 8 全掩码。 */
    static String mask(String plain) {
        if (isBlank(plain)) {
            return null;
        }
        if (plain.length() <= 8) {
            return "****";
        }
        return plain.substring(0, 4) + "****" + plain.substring(plain.length() - 4);
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }
}
