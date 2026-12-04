package com.pay.milipay.merchant.service;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.pay.milipay.common.error.BizException;
import com.pay.milipay.common.error.CommonErrorCode;
import com.pay.milipay.contracts.channel.ChannelQueryApi;
import com.pay.milipay.merchant.entity.ApplymentPO;
import com.pay.milipay.merchant.entity.MchProfilePO;
import com.pay.milipay.merchant.mapper.ApplymentMapper;
import com.pay.milipay.merchant.mapper.MchProfileMapper;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

/**
 * 商户管理/进件服务（P2-03 核心切片）。
 *
 * <p>进件入口由系统判定间连/直连（当前按 sourceNo 是否为空推导，三步判定证据字段留待补齐）；
 * 绑定号源只经 ChannelQueryApi 校验，禁止直接查 channel 表。</p>
 */
@Service
@ConditionalOnProperty(prefix = "pay.merchant", name = "enabled", havingValue = "true")
public class MerchantAdminService {

    public record MchView(Long id, String mchNo, String tenantId, String mchName, String spNo,
                          String entryMode, String categoryCode, String status, String riskLevel) {
    }

    public record ApplyView(String applyNo, String tenantId, String mchNo, String spNo,
                            String entryMode, String step, String status, String platformExplain) {
    }

    public record ApplyCommand(String mchNo, String spNo, String channelCode, String sceneCode,
                               String sourceNo, String categoryCode, String mchName,
                               String contractType) {
    }

    private final MchProfileMapper mchMapper;
    private final ApplymentMapper applymentMapper;
    private final ChannelQueryApi channelQueryApi;

    public MerchantAdminService(MchProfileMapper mchMapper, ApplymentMapper applymentMapper,
                                ChannelQueryApi channelQueryApi) {
        this.mchMapper = mchMapper;
        this.applymentMapper = applymentMapper;
        this.channelQueryApi = channelQueryApi;
    }

    public List<MchView> merchants(String status) {
        QueryWrapper<MchProfilePO> query = new QueryWrapper<>();
        if (status != null && !status.isBlank()) query.eq("status", status);
        query.orderByAsc("id");
        return mchMapper.selectList(query).stream()
                .map(m -> new MchView(m.id, m.mchNo, m.tenantId, m.mchName, m.spNo,
                        m.entryMode, m.categoryCode, m.status, m.riskLevel)).toList();
    }

    public MchView merchant(String tenantId, String mchNo) {
        MchProfilePO m = mchMapper.selectOne(new QueryWrapper<MchProfilePO>()
                .eq("tenant_id", tenantId).eq("mch_no", mchNo).last("LIMIT 1"));
        if (m == null) throw new BizException(CommonErrorCode.RESOURCE_NOT_FOUND);
        return new MchView(m.id, m.mchNo, m.tenantId, m.mchName, m.spNo,
                m.entryMode, m.categoryCode, m.status, m.riskLevel);
    }

    /**
     * 创建进件单：系统判定入口模式；有号源时必须能从 ChannelQueryApi 找到可用号源，
     * 否则拒绝，禁止绕过渠道能力绑定。
     */
    public ApplyView createApplyment(String tenantId, ApplyCommand command) {
        if (command == null || command.mchName() == null || command.categoryCode() == null
                || command.channelCode() == null) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        boolean directFlag = channelQueryApi.directExclusive(command.channelCode(), command.sourceNo());
        MchProfilePO existing = command.mchNo() == null ? null : mchMapper.selectOne(
                new QueryWrapper<MchProfilePO>().eq("tenant_id", tenantId)
                        .eq("mch_no", command.mchNo()).last("LIMIT 1"));
        String boundSpNo = existing == null ? null : existing.spNo;
        EntryModeResolver.Decision decision = EntryModeResolver.resolve(
                directFlag, boundSpNo, command.contractType());
        if (!decision.ok()) {
            throw new BizException(CommonErrorCode.ONBOARD_TYPE_CONFLICT, decision.conflictReason());
        }
        String entryMode = decision.entryMode();
        String spNo = "DIRECT".equals(entryMode) ? "0" : command.spNo();
        if ("INDIRECT".equals(entryMode) && (spNo == null || spNo.isBlank())) {
            throw new BizException(CommonErrorCode.ONBOARD_TYPE_CONFLICT, "间连进件缺少服务商");
        }
        if (!"DIRECT".equals(entryMode)) {
            boolean available = channelQueryApi.availableSources(tenantId, command.channelCode(), command.sceneCode())
                    .stream().anyMatch(s -> command.sourceNo() != null && command.sourceNo().equals(s.sourceNo()));
            if (!available) {
                throw new BizException(CommonErrorCode.NO_ROUTE, "号源不可用或不属于当前租户");
            }
        }
        ApplymentPO po = new ApplymentPO();
        po.applyNo = "AP" + System.currentTimeMillis() + UUID.randomUUID().toString().substring(0, 4);
        po.tenantId = tenantId;
        po.mchNo = command.mchNo();
        po.spNo = spNo;
        po.entryMode = entryMode;
        try {
            po.entryModeEvid = new com.fasterxml.jackson.databind.ObjectMapper()
                    .writeValueAsString(decision.evidence());
        } catch (Exception e) {
            throw new IllegalStateException("cannot serialize entry mode evidence", e);
        }
        po.step = "SUBMITTED";
        po.status = "PENDING";
        po.submittedAt = LocalDateTime.now();
        applymentMapper.insert(po);
        return new ApplyView(po.applyNo, tenantId, po.mchNo, po.spNo, po.entryMode,
                po.step, po.status, null);
    }

    public List<ApplyView> applyments(String tenantId, String mchNo) {
        QueryWrapper<ApplymentPO> query = new QueryWrapper<ApplymentPO>().eq("tenant_id", tenantId);
        if (mchNo != null && !mchNo.isBlank()) query.eq("mch_no", mchNo);
        query.orderByDesc("id");
        return applymentMapper.selectList(query).stream()
                .map(a -> new ApplyView(a.applyNo, a.tenantId, a.mchNo, a.spNo, a.entryMode,
                        a.step, a.status, a.platformExplain)).toList();
    }

    public ApplyView advance(String applyNo, String targetStep) {
        ApplymentPO po = applymentMapper.selectOne(new QueryWrapper<ApplymentPO>()
                .eq("apply_no", applyNo).last("LIMIT 1"));
        if (po == null) throw new BizException(CommonErrorCode.RESOURCE_NOT_FOUND);
        if (!ApplymentStateMachine.canTransition(po.step, targetStep)) {
            throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION);
        }
        po.step = targetStep;
        if ("ACTIVATED".equals(targetStep)) po.status = "PASSED";
        if ("REJECTED".equals(targetStep)) po.status = "REJECTED";
        applymentMapper.updateById(po);
        return new ApplyView(po.applyNo, po.tenantId, po.mchNo, po.spNo, po.entryMode,
                po.step, po.status, po.platformExplain);
    }
}
