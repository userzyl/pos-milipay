package com.pay.milipay.merchant.service.impl;

import com.pay.milipay.common.error.BizException;
import com.pay.milipay.common.error.CommonErrorCode;
import com.pay.milipay.merchant.repository.DirectAgreementHistoryRepository;
import com.pay.milipay.merchant.repository.DirectProfileRepository;
import com.pay.milipay.merchant.repository.MchProfileRepository;
import com.pay.milipay.merchant.repository.Query;
import com.pay.milipay.merchant.repository.Update;
import com.pay.milipay.merchant.repository.model.DirectAgreementHistoryPO;
import com.pay.milipay.merchant.repository.model.DirectProfilePO;
import com.pay.milipay.merchant.repository.model.MchProfilePO;
import com.pay.milipay.merchant.service.DirectMerchantService;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 直连商户生命周期实现（§7.1 / B-09）。
 *
 * <p>创建走"建档 + 签约 + 结算 + 能力"四合一同事务：任一步失败整体回滚，
 * 不允许出现"有档案但发不出交易"或"能收款不能结算"的半成品。</p>
 *
 * <p>归属哨兵：{@code sp_no} 固定 {@code "0"}，任何入参试图改成别的值直接拒绝
 * （§3.7 第 8 条 + §7.1.1 硬规则 1）。</p>
 */
@Service
@ConditionalOnProperty(prefix = "pay.merchant", name = "enabled", havingValue = "true")
public class DirectMerchantServiceImpl implements DirectMerchantService {

    /** 归属哨兵值：直连商户的 sp_no 恒为 "0"，禁空禁改。 */
    private static final String DIRECT_SP_SENTINEL = "0";
    private static final List<String> SETTLE_MODES = List.of("T0", "T1", "T7", "CUSTOM");
    private static final int MAX_PAGE_SIZE = 200;

    private final MchProfileRepository mchRepository;
    private final DirectProfileRepository directRepository;
    /** S04（§7.1.3）：签约版本台账；未装配（单测旧构造）时只保留原地指向不落历史。 */
    private final DirectAgreementHistoryRepository agreementHistoryRepository;

    /** §7.1.2 列表补列：KYC 状态 / 待办数；可选装配。 */
    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private com.pay.milipay.merchant.repository.KycRepository kycRepository;

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private com.pay.milipay.merchant.repository.ApplymentRepository applymentRepository;

    public DirectMerchantServiceImpl(MchProfileRepository mchRepository,
                                     DirectProfileRepository directRepository) {
        this(mchRepository, directRepository, null);
    }

    /** 生产构造（Spring 装配用）：三参版本必须显式标注，否则多构造导致启动失败。 */
    @org.springframework.beans.factory.annotation.Autowired
    public DirectMerchantServiceImpl(MchProfileRepository mchRepository,
                                     DirectProfileRepository directRepository,
                                     DirectAgreementHistoryRepository agreementHistoryRepository) {
        this.mchRepository = mchRepository;
        this.directRepository = directRepository;
        this.agreementHistoryRepository = agreementHistoryRepository;
    }

    @Override
    public List<DirectView> list(String status, String keyword, int page, int pageSize) {
        int size = Math.min(Math.max(pageSize, 1), MAX_PAGE_SIZE);
        int current = Math.max(page, 1);
        Query<MchProfilePO> query = new Query<>();
        query.and(w -> w.eq("entry_mode", "DIRECT").or().eq("sp_no", DIRECT_SP_SENTINEL));
        if (status != null && !status.isBlank()) {
            query.eq("status", status);
        }
        if (keyword != null && !keyword.isBlank()) {
            query.and(w -> w.like("mch_no", keyword).or().like("mch_name", keyword));
        }
        query.orderByAsc("id").last("LIMIT " + size + " OFFSET " + (long) (current - 1) * size);
        List<MchProfilePO> rows = mchRepository.selectList(query);
        List<DirectView> result = new ArrayList<>();
        for (MchProfilePO row : rows) {
            DirectProfilePO direct = directRepository.selectOne(new Query<DirectProfilePO>()
                    .eq("tenant_id", row.tenantId).eq("mch_no", row.mchNo).last("LIMIT 1"));
            result.add(toView(row, direct));
        }
        return result;
    }

    @Override
    public DirectView detail(String tenantId, String mchNo) {
        MchProfilePO mch = requireDirect(tenantId, mchNo);
        DirectProfilePO direct = directRepository.selectOne(new Query<DirectProfilePO>()
                .eq("tenant_id", tenantId).eq("mch_no", mchNo).last("LIMIT 1"));
        return toView(mch, direct);
    }

    /** 四合一建档：建档 + 签约 + 结算配置 + 能力，任一步失败整体回滚。 */
    @Override
    @Transactional
    public DirectView create(CreateCommand command) {
        validateCreate(command);
        if (mchRepository.selectCount(new Query<MchProfilePO>()
                .eq("tenant_id", command.tenantId())
                .eq("mch_no", command.mchNo())) > 0) {
            throw new BizException(CommonErrorCode.ONBOARD_TYPE_CONFLICT, "直连商户号已存在");
        }
        LocalDateTime now = LocalDateTime.now();
        // ① 建档：归属标识固定 0（哨兵值，禁空）
        MchProfilePO mch = new MchProfilePO();
        mch.version = 0;
        mch.createdAt = now;
        mch.updatedAt = now;
        mch.createdBy = blankToDefault(command.operator(), "system");
        mch.tenantId = command.tenantId();
        mch.mchNo = command.mchNo();
        mch.mchName = command.mchName();
        mch.spNo = DIRECT_SP_SENTINEL;
        mch.categoryCode = command.categoryCode();
        mch.entryMode = "DIRECT";
        mch.channelCode = command.channelCode();
        mch.sourceNo = null;
        mch.reportStatus = "REPORTED";
        mch.riskLevel = "L1";
        // 未完成签约前状态保持 APPLYING：可登录但不能下单
        mch.status = "APPLYING";
        mchRepository.insert(mch);

        // ② 渠道签约 + ③ 结算配置 + ④ 能力开通
        DirectProfilePO direct = new DirectProfilePO();
        direct.version = 0;
        direct.createdAt = now;
        direct.updatedAt = now;
        direct.createdBy = blankToDefault(command.operator(), "system");
        direct.tenantId = command.tenantId();
        direct.mchNo = command.mchNo();
        direct.channelCode = command.channelCode();
        direct.channelMchNo = command.channelMchNo();
        direct.agreementVersion = command.agreementVersion();
        direct.effectiveFrom = command.effectiveFrom() == null ? now : command.effectiveFrom();
        direct.expireAt = command.expireAt();
        direct.settleMode = command.settleMode();
        // F09 / P1-3：结算账户不在创建事务内写入，也不接受入参（一律置空）。
        // 创建完成后必须走专用验真流程：/v1/admin/settle-account/apply
        // （户名一致性）→ 双人复核 → T+1 生效（§5.2.1 / 09 清单 F09）。
        direct.accountRefMasked = null;
        direct.combinePayEnabled = Boolean.TRUE.equals(command.combinePayEnabled()) ? 1 : 0;
        direct.capabilities = joinCapabilities(command.capabilities());
        directRepository.insert(direct);

        // S04（§7.1.3）：初始签约版本入台账，历史可回溯
        recordAgreementHistory(direct, command.operator(), null);

        // 签约齐备 → 转 ACTIVE（可下单）
        mch.status = "ACTIVE";
        mchRepository.update(mch, new Update<MchProfilePO>()
                .eq("id", mch.id).eq("tenant_id", mch.tenantId));
        return toView(mch, direct);
    }

    @Override
    @Transactional
    public DirectView update(UpdateCommand command) {
        MchProfilePO mch = requireDirect(command.tenantId(), command.mchNo());
        DirectProfilePO direct = directRepository.selectOne(new Query<DirectProfilePO>()
                .eq("tenant_id", command.tenantId()).eq("mch_no", command.mchNo()).last("LIMIT 1"));
        if (direct == null) {
            throw new BizException(CommonErrorCode.RESOURCE_NOT_FOUND, "签约信息缺失");
        }
        if (command.mchName() != null) {
            mch.mchName = command.mchName();
        }
        if (command.categoryCode() != null) {
            mch.categoryCode = command.categoryCode();
        }
        if (command.settleMode() != null) {
            assertSettleMode(command.settleMode());
            direct.settleMode = command.settleMode();
        }
        // F09：结算账户禁止在通用更新接口直改；必须走 /v1/admin/settle-account/apply → review。
        // 请求体若带 account_ref_masked 一律忽略（仅保留展示字段的旧值）。
        if (command.combinePayEnabled() != null) {
            direct.combinePayEnabled = command.combinePayEnabled() ? 1 : 0;
        }
        if (command.capabilities() != null) {
            direct.capabilities = joinCapabilities(command.capabilities());
        }
        direct.updatedAt = LocalDateTime.now();
        direct.updatedBy = blankToDefault(command.operator(), "system");
        directRepository.updateById(direct);
        mch.updatedAt = LocalDateTime.now();
        mch.updatedBy = blankToDefault(command.operator(), "system");
        mchRepository.updateById(mch);
        return toView(mch, direct);
    }

    /** 换商户号 = 重新签约：不允许原地改（§7.1.3）。 */
    @Override
    @Transactional
    public DirectView reSign(ReSignCommand command) {
        MchProfilePO mch = requireDirect(command.tenantId(), command.mchNo());
        DirectProfilePO direct = directRepository.selectOne(new Query<DirectProfilePO>()
                .eq("tenant_id", command.tenantId()).eq("mch_no", command.mchNo()).last("LIMIT 1"));
        if (direct == null) {
            throw new BizException(CommonErrorCode.RESOURCE_NOT_FOUND);
        }
        if (isBlank(command.channelMchNo()) || isBlank(command.agreementVersion())) {
            throw new BizException(CommonErrorCode.PARAM_MISSING,
                    "换商户号需重新签约：渠道商户号与协议版本必填");
        }
        // 历史交易按原商户号追溯：签发新版协议 = 新落一条签约版本记录
        // （direct_agreement_history 版本递增/新行，§7.1.3），不原地覆盖旧版本；
        // direct_profile 仅保留最新生效指向。
        direct.agreementVersion = command.agreementVersion();
        direct.channelMchNo = command.channelMchNo();
        direct.effectiveFrom = command.effectiveFrom() == null
                ? LocalDateTime.now() : command.effectiveFrom();
        direct.expireAt = command.expireAt();
        direct.updatedAt = LocalDateTime.now();
        direct.updatedBy = blankToDefault(command.operator(), "system");
        directRepository.updateById(direct);
        recordAgreementHistory(direct, command.operator(), "换商户号重新签约");
        return toView(mch, direct);
    }

    /** 关合单：直连停用前置（§7.1.4）。 */
    @Override
    @Transactional
    public DirectView disableCombine(String tenantId, String mchNo, String operator) {
        MchProfilePO mch = requireDirect(tenantId, mchNo);
        DirectProfilePO direct = directRepository.selectOne(new Query<DirectProfilePO>()
                .eq("tenant_id", tenantId).eq("mch_no", mchNo).last("LIMIT 1"));
        if (direct == null) {
            throw new BizException(CommonErrorCode.RESOURCE_NOT_FOUND);
        }
        direct.combinePayEnabled = 0;
        direct.updatedAt = LocalDateTime.now();
        direct.updatedBy = blankToDefault(operator, "system");
        directRepository.updateById(direct);
        return toView(mch, direct);
    }

    /**
     * 是否已签约且在有效期内。
     *
     * <p>trade 在下单前置调用：返回 false 时抛"未签约"，<b>不是</b>"系统异常"
     * （§7.1.1 硬规则 2）。</p>
     */
    @Override
    public boolean signedAndActive(String tenantId, String mchNo) {
        MchProfilePO mch = mchRepository.selectOne(new Query<MchProfilePO>()
                .eq("tenant_id", tenantId).eq("mch_no", mchNo)
                .eq("entry_mode", "DIRECT").last("LIMIT 1"));
        if (mch == null || !"ACTIVE".equals(mch.status)) {
            return false;
        }
        DirectProfilePO direct = directRepository.selectOne(new Query<DirectProfilePO>()
                .eq("tenant_id", tenantId).eq("mch_no", mchNo).last("LIMIT 1"));
        if (direct == null || isBlank(direct.channelMchNo) || isBlank(direct.agreementVersion)) {
            return false;
        }
        return direct.expireAt == null || direct.expireAt.isAfter(LocalDateTime.now());
    }

    /** S04（§7.1.3）：签约版本新落一行；台账未装配时跳过（保留原地指向，不阻塞签约）。 */
    private void recordAgreementHistory(DirectProfilePO direct, String operator, String remark) {
        if (agreementHistoryRepository == null) {
            return;
        }
        DirectAgreementHistoryPO po = new DirectAgreementHistoryPO();
        po.version = 0;
        po.createdAt = LocalDateTime.now();
        po.updatedAt = LocalDateTime.now();
        po.createdBy = blankToDefault(operator, "system");
        po.tenantId = direct.tenantId;
        po.mchNo = direct.mchNo;
        po.channelCode = direct.channelCode;
        po.channelMchNo = direct.channelMchNo;
        po.agreementVersion = direct.agreementVersion;
        po.effectiveFrom = direct.effectiveFrom;
        po.expireAt = direct.expireAt;
        po.operator = blankToDefault(operator, "system");
        po.remark = remark;
        agreementHistoryRepository.insert(po);
    }

    // ===== 校验 =====

    private void validateCreate(CreateCommand command) {
        if (command == null || isBlank(command.tenantId()) || isBlank(command.mchNo())
                || isBlank(command.mchName())) {
            throw new BizException(CommonErrorCode.PARAM_MISSING, "租户、商户号、商户名必填");
        }
        if (isBlank(command.channelCode()) || isBlank(command.channelMchNo())
                || isBlank(command.agreementVersion())) {
            throw new BizException(CommonErrorCode.PARAM_MISSING,
                    "渠道签约信息必填：渠道、渠道商户号、协议版本");
        }
        assertSettleMode(command.settleMode());
        // F09 / 09 清单 F09 口径（P1-3）：创建接口不再接受、也不再要求结算账户。
        // 结算账户只能走专用验真流程：/v1/admin/settle-account/apply（户名一致性）
        // → 双人复核 → T+1 生效（§5.2.1）；创建只落 direct_profile，不写结算账户。
        if (Boolean.TRUE.equals(command.combinePayEnabled())) {
            assertCombinePrerequisites(command.capabilities());
        }
    }

    private static void assertSettleMode(String settleMode) {
        String value = settleMode == null ? "" : settleMode.trim().toUpperCase(Locale.ROOT);
        if (!SETTLE_MODES.contains(value)) {
            throw new BizException(CommonErrorCode.PARAM_MISSING,
                    "结算周期只能是 " + SETTLE_MODES);
        }
    }

    /**
     * 合单四前置（§7 表）：合单需要额外的场景与能力，缺一不允许开。
     *
     * <p>四前置的官方细节见 §4.7；这里做最小集合校验，避免"开关打开但发不出合单"。</p>
     */
    private static void assertCombinePrerequisites(List<String> capabilities) {
        if (capabilities == null || capabilities.isEmpty()) {
            throw new BizException(CommonErrorCode.PARAM_MISSING,
                    "开启合单必须同时开通分账与退款能力（合单四前置）");
        }
        List<String> normalized = capabilities.stream()
                .filter(v -> v != null).map(v -> v.trim().toUpperCase(Locale.ROOT)).toList();
        if (!normalized.contains(CAP_SPLIT) || !normalized.contains(CAP_REFUND)) {
            throw new BizException(CommonErrorCode.PARAM_MISSING,
                    "开启合单必须同时开通 SPLIT 与 REFUND（合单四前置）");
        }
    }

    private MchProfilePO requireDirect(String tenantId, String mchNo) {
        MchProfilePO mch = mchRepository.selectOne(new Query<MchProfilePO>()
                .eq("tenant_id", tenantId).eq("mch_no", mchNo).last("LIMIT 1"));
        if (mch == null || !"DIRECT".equals(mch.entryMode)) {
            throw new BizException(CommonErrorCode.RESOURCE_NOT_FOUND, "直连商户不存在");
        }
        return mch;
    }

    private static String joinCapabilities(List<String> capabilities) {
        if (capabilities == null || capabilities.isEmpty()) {
            return "";
        }
        return String.join(",", capabilities.stream()
                .filter(v -> v != null && !v.isBlank())
                .map(v -> v.trim().toUpperCase(Locale.ROOT))
                .distinct().toList());
    }

    private DirectView toView(MchProfilePO mch, DirectProfilePO direct) {
        List<String> caps = direct == null || direct.capabilities == null || direct.capabilities.isBlank()
                ? List.of()
                : Arrays.stream(direct.capabilities.split(","))
                        .map(String::trim).filter(v -> !v.isEmpty()).toList();
        return new DirectView(mch.tenantId, mch.mchNo, mch.mchName, mch.categoryCode, mch.status,
                direct == null ? null : direct.channelCode,
                direct == null ? null : direct.channelMchNo,
                direct == null ? null : direct.agreementVersion,
                direct == null ? null : direct.expireAt,
                direct != null && direct.combinePayEnabled != null && direct.combinePayEnabled == 1,
                caps,
                direct == null ? null : direct.settleMode,
                direct == null ? null : direct.accountRefMasked,
                mch.riskLevel,
                kycStatus(mch.tenantId, mch.mchNo),
                todoCount(mch.tenantId, mch.mchNo));
    }

    private String kycStatus(String tenantId, String mchNo) {
        if (kycRepository == null) {
            return null;
        }
        com.pay.milipay.merchant.repository.model.KycPO kyc = kycRepository.selectOne(
                new Query<com.pay.milipay.merchant.repository.model.KycPO>()
                        .eq("tenant_id", tenantId).eq("mch_no", mchNo)
                        .orderByDesc("id").last("LIMIT 1"));
        return kyc == null ? null : kyc.status;
    }

    private long todoCount(String tenantId, String mchNo) {
        if (applymentRepository == null) {
            return 0L;
        }
        Long count = applymentRepository.selectCount(
                new Query<com.pay.milipay.merchant.repository.model.ApplymentPO>()
                        .eq("tenant_id", tenantId).eq("mch_no", mchNo)
                        .in("status", List.of("SUBMITTED", "REVIEWING", "REPORTING", "APPROVING")));
        return count == null ? 0L : count;
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }

    private static String blankToDefault(String value, String fallback) {
        return isBlank(value) ? fallback : value;
    }
}
