package com.pay.milipay.risk.service;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.pay.milipay.common.error.BizException;
import com.pay.milipay.common.error.CommonErrorCode;
import com.pay.milipay.risk.entity.LegalHoldPO;
import com.pay.milipay.risk.mapper.LegalHoldMapper;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

/**
 * 司法保全登记与解除（01/19 §8.1，26 T-90）。
 *
 * <p>登记必须带来函单位与文号；保全默认阻断归档、销毁、清理三条链，任一链漏堵都会出现
 * “自动归档把诉讼证据删掉”。解除必须填写审批人并留解除时刻，不得物理删除记录。</p>
 */
@Service
@ConditionalOnProperty(prefix = "pay.risk", name = "enabled", havingValue = "true")
public class LegalHoldService {

    /** 保全登记时默认阻断的三条链路（01/19 §8.1 优先级链）。 */
    public static final String DEFAULT_BLOCK_TARGETS = "[\"ARCHIVE\",\"DESTROY\",\"CLEANUP\"]";
    private static final Set<String> SCOPE_TYPES = Set.of("MCH", "ACCOUNT", "ORDER", "TENANT");

    private final LegalHoldMapper holdMapper;

    public LegalHoldService(LegalHoldMapper holdMapper) {
        this.holdMapper = holdMapper;
    }

    public record RegisterCommand(String tenantId, String scopeType, String scopeRef, String reason,
                                  String authority, String docRef, String blockTargets) {
    }

    /**
     * 登记保全。
     *
     * @param command 登记命令；authority/docRef 为 §8.1 要求的来函单位与文号
     * @return 保全记录
     */
    public LegalHoldPO register(RegisterCommand command) {
        if (command == null || isBlank(command.tenantId()) || isBlank(command.scopeRef())
                || isBlank(command.reason())) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        String scopeType = upper(command.scopeType());
        if (scopeType == null || !SCOPE_TYPES.contains(scopeType)) {
            throw new BizException(CommonErrorCode.PARAM_MISSING, "保全范围类型必须是 MCH/ACCOUNT/ORDER/TENANT");
        }
        if (isBlank(command.authority()) || isBlank(command.docRef())) {
            // 无来函单位/文号的“保全”无法向监管或法务证明来源，不允许登记
            throw new BizException(CommonErrorCode.PARAM_MISSING, "保全登记必须带来函单位与文书编号");
        }
        LegalHoldPO po = new LegalHoldPO();
        po.holdNo = "LH" + System.currentTimeMillis() + UUID.randomUUID().toString().substring(0, 4);
        po.tenantId = command.tenantId();
        po.scopeType = scopeType;
        po.scopeRef = command.scopeRef();
        po.blockTargets = isBlank(command.blockTargets()) ? DEFAULT_BLOCK_TARGETS : command.blockTargets();
        po.reason = truncate(command.reason(), 256);
        po.authority = command.authority();
        po.docRef = command.docRef();
        po.registeredAt = LocalDateTime.now();
        po.status = "ACTIVE";
        holdMapper.insert(po);
        return po;
    }

    /**
     * 解除保全。解除凭证（来函机关解除文书）在审批单中留存，本表只记录审批人与解除时刻。
     *
     * @param holdNo   保全号
     * @param approver 解除审批人
     * @return 解除后的记录
     */
    public LegalHoldPO release(String holdNo, String approver) {
        if (isBlank(holdNo) || isBlank(approver)) {
            throw new BizException(CommonErrorCode.PARAM_MISSING, "解除保全必须提供保全号与审批人");
        }
        LegalHoldPO po = holdMapper.selectOne(new QueryWrapper<LegalHoldPO>()
                .eq("hold_no", holdNo).last("LIMIT 1"));
        if (po == null) {
            throw new BizException(CommonErrorCode.RESOURCE_NOT_FOUND);
        }
        if ("RELEASED".equals(po.status)) {
            return po;
        }
        po.status = "RELEASED";
        po.releasedAt = LocalDateTime.now();
        po.approver = approver;
        holdMapper.updateById(po);
        return po;
    }

    public List<LegalHoldPO> list(String tenantId, String status) {
        QueryWrapper<LegalHoldPO> query = new QueryWrapper<LegalHoldPO>().orderByDesc("registered_at");
        if (!isBlank(tenantId)) {
            query.eq("tenant_id", tenantId);
        }
        if (!isBlank(status)) {
            query.eq("status", upper(status));
        }
        return holdMapper.selectList(query);
    }

    /** 行政查询：列出覆盖该主体的全部 ACTIVE 保全（含 TENANT 级）。 */
    public List<LegalHoldPO> activeFor(String tenantId, String scopeType, String scopeRef) {
        if (isBlank(tenantId) || isBlank(scopeType) || isBlank(scopeRef)) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        return holdMapper.selectList(new QueryWrapper<LegalHoldPO>()
                .eq("tenant_id", tenantId)
                .eq("status", "ACTIVE")
                .and(w -> w.eq("scope_type", scopeType).eq("scope_ref", scopeRef)
                        .or().eq("scope_type", "TENANT").eq("scope_ref", tenantId))
                .orderByDesc("registered_at"));
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }

    private static String upper(String value) {
        return value == null ? null : value.trim().toUpperCase();
    }

    private static String truncate(String value, int max) {
        return value.length() <= max ? value : value.substring(0, max);
    }
}
