package com.pay.milipay.govern.service.impl;

import com.pay.milipay.common.error.BizException;
import com.pay.milipay.common.error.CommonErrorCode;
import com.pay.milipay.contracts.govern.ActAsApi;
import com.pay.milipay.govern.domain.ActAsPolicy;
import com.pay.milipay.govern.mapper.ActAsRequestMapper;
import com.pay.milipay.govern.repository.ActAsLogRepository;
import com.pay.milipay.govern.repository.model.ActAsLogPO;
import com.pay.milipay.govern.service.ActAsService;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** §15.2 代操作实现：双人复核、24 小时失效、资金动作拦截、脱敏快照与进入/退出审计。 */
@Service
@ConditionalOnProperty(prefix = "pay.govern", name = "enabled", havingValue = "true")
public class ActAsServiceImpl implements ActAsService {

    private final ActAsRequestMapper mapper;
    private final ActAsLogRepository logRepository;

    public ActAsServiceImpl(ActAsRequestMapper mapper, ActAsLogRepository logRepository) {
        this.mapper = mapper;
        this.logRepository = logRepository;
    }

    @Override
    @Transactional
    public Map<String, Object> apply(ApplyCommand command) {
        if (command == null) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        ActAsPolicy.assertRequest(command.reason(), command.targetTenantId(),
                command.startAt(), command.expireAt());
        ActAsPolicy.assertScopeAllowed(command.scopeJson());
        String requestNo = "AR" + System.currentTimeMillis()
                + UUID.randomUUID().toString().substring(0, 4);
        mapper.insertRequest(requestNo, command.applicantId(), command.applicantTenantId(),
                command.targetTenantId(), command.reason(),
                ActAsPolicy.maskSnapshot(command.scopeJson()), command.startAt(),
                command.expireAt());
        return mapper.findRequest(requestNo);
    }

    @Override
    @Transactional
    public Map<String, Object> approve(String requestNo, String approver) {
        Map<String, Object> row = requireRequest(requestNo);
        String applicant = str(row, "applicantId");
        ActAsPolicy.assertApprover(applicant, approver);
        ActAsPolicy.assertScopeAllowed(str(row, "scopeJson"));
        if (!"PENDING".equals(str(row, "status"))) {
            throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION,
                    "仅待审批的代操作申请可审批，当前状态：" + str(row, "status"));
        }
        LocalDateTime now = LocalDateTime.now();
        String approver1 = str(row, "approver1Id");
        int updated;
        if (approver1 == null || approver1.isBlank()) {
            updated = mapper.approveFirst(requestNo, approver, now);
        } else {
            if (approver1.equalsIgnoreCase(approver)) {
                throw new BizException(CommonErrorCode.NO_PERMISSION,
                        "双人复核要求第二个审批人与第一个不同（§15.2）");
            }
            updated = mapper.approveSecond(requestNo, approver, now);
        }
        if (updated == 0) {
            throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION, "审批状态已变化，请刷新");
        }
        return mapper.findRequest(requestNo);
    }

    @Override
    @Transactional
    public Map<String, Object> reject(String requestNo, String approver) {
        Map<String, Object> row = requireRequest(requestNo);
        ActAsPolicy.assertApprover(str(row, "applicantId"), approver);
        if (mapper.reject(requestNo, approver, LocalDateTime.now()) == 0) {
            throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION, "仅待审批申请可驳回");
        }
        return mapper.findRequest(requestNo);
    }

    @Override
    public Page list(String applicantId, String targetTenantId, String status, int page, int size) {
        int current = Math.max(1, page);
        int limit = Math.min(Math.max(size, 1), 200);
        int offset = (current - 1) * limit;
        long total = mapper.count(applicantId, targetTenantId, status);
        List<Map<String, Object>> list =
                mapper.list(applicantId, targetTenantId, status, offset, limit);
        return new Page(list, total, (long) offset + list.size() < total);
    }

    @Override
    public boolean canEnter(String approvalNo, String operatorId, String targetTenantId) {
        if (approvalNo == null || approvalNo.isBlank()) {
            return false;
        }
        Map<String, Object> row = mapper.findByApprovalNo(approvalNo);
        if (row == null
                || !"ACTIVE".equals(str(row, "status"))
                || !targetTenantId.equals(str(row, "targetTenantId"))
                || !operatorId.equals(str(row, "applicantId"))) {
            return false;
        }
        try {
            ActAsPolicy.assertActive(localDateTime(row.get("requestedStartAt")),
                    localDateTime(row.get("requestedExpireAt")), LocalDateTime.now());
            return true;
        } catch (BizException e) {
            mapper.expire(str(row, "requestNo"), LocalDateTime.now());
            return false;
        }
    }

    @Override
    public void recordEnter(Entry entry) {
        insertLog(entry, "ENTER " + (entry.actionSummary() == null ? "" : entry.actionSummary()));
    }

    @Override
    public void recordExit(Entry entry) {
        insertLog(entry, "EXIT " + (entry.actionSummary() == null ? "" : entry.actionSummary()));
    }

    private void insertLog(Entry entry, String summary) {
        ActAsLogPO po = new ActAsLogPO();
        po.operatorId = entry.operatorId();
        po.agentTenantId = entry.agentTenantId();
        po.targetTenantId = entry.targetTenantId();
        po.scopeJson = ActAsPolicy.maskSnapshot(entry.scopeJson());
        po.approvalNo = entry.approvalNo();
        po.startAt = entry.startAt() == null ? LocalDateTime.now() : entry.startAt();
        po.expireAt = entry.expireAt() == null
                ? LocalDateTime.now().plusHours(ActAsPolicy.MAX_HOURS) : entry.expireAt();
        po.actionSummary = summary.trim();
        po.createdBy = entry.operatorId();
        po.traceId = entry.traceId();
        logRepository.insert(po);
    }

    private Map<String, Object> requireRequest(String requestNo) {
        if (requestNo == null || requestNo.isBlank()) {
            throw new BizException(CommonErrorCode.PARAM_MISSING, "代操作申请号必填");
        }
        Map<String, Object> row = mapper.findRequest(requestNo);
        if (row == null) {
            throw new BizException(CommonErrorCode.RESOURCE_NOT_FOUND);
        }
        return row;
    }

    private static String str(Map<String, Object> row, String key) {
        Object value = row.get(key);
        return value == null ? null : value.toString();
    }

    private static LocalDateTime localDateTime(Object value) {
        if (value instanceof LocalDateTime ldt) {
            return ldt;
        }
        if (value instanceof java.sql.Timestamp ts) {
            return ts.toLocalDateTime();
        }
        return null;
    }
}
