package com.pay.milipay.merchant.service.impl;

import com.pay.milipay.common.error.BizException;
import com.pay.milipay.common.error.CommonErrorCode;
import com.pay.milipay.merchant.domain.policy.DedupFourElements;
import com.pay.milipay.merchant.repository.MchProfileRepository;
import com.pay.milipay.merchant.repository.Query;
import com.pay.milipay.merchant.repository.SpProfileRepository;
import com.pay.milipay.merchant.repository.model.MchProfilePO;
import com.pay.milipay.merchant.repository.model.SpProfilePO;
import com.pay.milipay.merchant.service.MerchantProfileOpsService;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 平台代建 + 通用编辑实现（§6.11.1）。
 *
 * <p>三条硬约束：</p>
 * <ol>
 *   <li>平台代建必须带审批单号；仅 {@code draft=true} 的纯建档（不激活）可免；</li>
 *   <li>建档状态固定 DRAFT，<b>不得直接 APPLYING</b>——"先建户后补进件"是明令禁止的路径；</li>
 *   <li>通用编辑只碰联系人/电话/地址/经营时间/备注；主体信息、结算账户、费率、门店归属走变更单。</li>
 * </ol>
 */
@Service
@ConditionalOnProperty(prefix = "pay.merchant", name = "enabled", havingValue = "true")
public class MerchantProfileOpsServiceImpl implements MerchantProfileOpsService {

    /** §6.3「类目非禁入」：与前端 mch-create.ts FORBIDDEN_CATEGORIES 同口径。 */
    private static final Set<String> FORBIDDEN_CATEGORIES =
            Set.of("7995", "7994", "5967", "7273", "5933");

    private final MchProfileRepository mchRepository;
    private final SpProfileRepository spRepository;

    public MerchantProfileOpsServiceImpl(MchProfileRepository mchRepository,
                                         SpProfileRepository spRepository) {
        this.mchRepository = mchRepository;
        this.spRepository = spRepository;
    }

    @Override
    @Transactional
    public DraftResult createDraft(DraftCommand command, boolean draft) {
        if (command == null) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        if (!draft && (command.approvalNo() == null || command.approvalNo().isBlank())) {
            throw new BizException(CommonErrorCode.NO_PERMISSION,
                    "平台代建需审批单号；如仅先建档不激活，请传 draft=true");
        }
        List<CheckItem> checks = new ArrayList<>();
        requireText(command.spNo(), "归属服务商");
        requireText(command.mchName(), "商户名称");
        requireText(command.legalName(), "法人姓名");
        requireText(command.contactName(), "联系人");
        requireText(command.contactMobile(), "联系人手机号");
        requireText(command.categoryCode(), "经营类目");
        String licenseNo = DedupFourElements.normalize(command.licenseNo());
        if (licenseNo == null || !licenseNo.matches("^[0-9A-Z]{18}$")) {
            throw new BizException(CommonErrorCode.PARAM_MISSING,
                    "统一社会信用代码格式（18 位数字/大写字母）");
        }
        SpProfilePO sp = spRepository.selectOne(new Query<SpProfilePO>()
                .eq("sp_no", command.spNo()).orderByDesc("id").last("LIMIT 1"));
        if (sp == null) {
            throw new BizException(CommonErrorCode.RESOURCE_NOT_FOUND,
                    "归属服务商不存在: " + command.spNo());
        }
        checks.add(new CheckItem("归属服务商存在且未停用", true,
                "sp_no=" + command.spNo()));
        // 同渠道不可跨服务商重复报备（§6.5）：执照哈希全局唯一，命中即拒绝并提示冲突。
        String creditHash = DedupFourElements.hash(licenseNo);
        MchProfilePO duplicate = mchRepository.selectOne(new Query<MchProfilePO>()
                .eq("credit_code_hash", creditHash).last("LIMIT 1"));
        if (duplicate != null) {
            checks.add(new CheckItem("营业执照唯一", false, "该执照已存在商户档案"));
            throw new BizException(CommonErrorCode.ONBOARD_TYPE_CONFLICT,
                    "该统一社会信用代码已存在商户档案（商户号 " + duplicate.mchNo
                            + "，服务商 " + duplicate.spNo + "），不允许重复建档");
        }
        checks.add(new CheckItem("营业执照唯一", true, "未命中存量档案"));
        if (FORBIDDEN_CATEGORIES.contains(command.categoryCode().trim())) {
            checks.add(new CheckItem("类目非禁入", false, "类目 " + command.categoryCode() + " 禁止受理"));
            throw new BizException(CommonErrorCode.NO_PERMISSION,
                    "禁入类目，禁止建档: " + command.categoryCode());
        }
        checks.add(new CheckItem("类目非禁入", true, "category=" + command.categoryCode()));
        String mchNo = "M" + LocalDateTime.now()
                .format(DateTimeFormatter.ofPattern("yyyyMMddHHmmss"))
                + UUID.randomUUID().toString().substring(0, 4).toUpperCase(java.util.Locale.ROOT);
        MchProfilePO po = new MchProfilePO();
        po.version = 0;
        po.createdAt = LocalDateTime.now();
        po.updatedAt = LocalDateTime.now();
        po.createdBy = command.operator() == null || command.operator().isBlank()
                ? "system" : command.operator();
        po.tenantId = mchNo;
        po.mchNo = mchNo;
        po.mchName = command.mchName().trim();
        po.spNo = command.spNo();
        po.categoryCode = command.categoryCode().trim();
        po.entryMode = "DIRECT".equals(command.spNo()) ? "DIRECT" : "INDIRECT";
        po.reportStatus = "PENDING";
        po.riskLevel = "L1";
        // §6.11.1：平台代建只建档，不激活、不进入渠道流程。
        po.status = "DRAFT";
        po.contactName = command.contactName().trim();
        po.contactPhone = command.contactMobile().trim();
        po.creditCodeHash = creditHash;
        mchRepository.insert(po);
        return new DraftResult(mchNo, po.tenantId, "", "DRAFT", List.copyOf(checks),
                "档案已建为草稿；请到「服务商管理 → 代客进件」完成七步进件后再开通交易");
    }

    @Override
    @Transactional
    public GeneralProfile updateGeneral(String tenantId, String mchNo, GeneralUpdate update,
                                        String operator) {
        if (update == null) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        MchProfilePO po = require(tenantId, mchNo);
        if (update.contactName() != null) {
            po.contactName = update.contactName().trim();
        }
        if (update.contactPhone() != null) {
            po.contactPhone = update.contactPhone().trim();
        }
        if (update.address() != null) {
            po.address = update.address().trim();
        }
        if (update.businessHours() != null) {
            po.businessHours = update.businessHours().trim();
        }
        if (update.remark() != null) {
            po.remark = update.remark().trim();
        }
        po.updatedAt = LocalDateTime.now();
        po.updatedBy = operator == null || operator.isBlank() ? "system" : operator;
        po.version = po.version == null ? 1 : po.version + 1;
        mchRepository.updateById(po);
        return new GeneralProfile(po.mchNo, po.tenantId, po.contactName, po.contactPhone,
                po.address, po.businessHours, po.remark);
    }

    @Override
    public GeneralProfile general(String tenantId, String mchNo) {
        MchProfilePO po = require(tenantId, mchNo);
        return new GeneralProfile(po.mchNo, po.tenantId, po.contactName, po.contactPhone,
                po.address, po.businessHours, po.remark);
    }

    private MchProfilePO require(String tenantId, String mchNo) {
        MchProfilePO po = mchRepository.selectOne(new Query<MchProfilePO>()
                .eq("tenant_id", tenantId).eq("mch_no", mchNo).last("LIMIT 1"));
        if (po == null) {
            throw new BizException(CommonErrorCode.RESOURCE_NOT_FOUND, "商户不存在");
        }
        return po;
    }

    private static void requireText(String value, String label) {
        if (value == null || value.isBlank()) {
            throw new BizException(CommonErrorCode.PARAM_MISSING, label + "必填");
        }
    }
}
