package com.pay.milipay.govern.service.impl;

import com.pay.milipay.common.error.BizException;
import com.pay.milipay.common.error.CommonErrorCode;
import com.pay.milipay.govern.mapper.AlertSilenceMapper;
import com.pay.milipay.govern.service.AlertSilenceService;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** §15.5 告警静默实现：审批人必填、到期自动恢复（EXPIRED）。 */
@Service
@ConditionalOnProperty(prefix = "pay.govern", name = "enabled", havingValue = "true")
public class AlertSilenceServiceImpl implements AlertSilenceService {

    private final AlertSilenceMapper mapper;

    public AlertSilenceServiceImpl(AlertSilenceMapper mapper) {
        this.mapper = mapper;
    }

    @Override
    @Transactional
    public Map<String, Object> create(CreateCommand command) {
        if (command == null) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        if (command.ruleCode() == null || command.ruleCode().isBlank()) {
            throw new BizException(CommonErrorCode.PARAM_MISSING, "告警规则编码必填");
        }
        if (command.reason() == null || command.reason().isBlank()) {
            throw new BizException(CommonErrorCode.PARAM_MISSING, "静默原因必填");
        }
        if (command.approver() == null || command.approver().isBlank()) {
            throw new BizException(CommonErrorCode.NO_PERMISSION, "静默必须有审批人（§15.5）");
        }
        LocalDateTime now = LocalDateTime.now();
        LocalDateTime start = command.startAt() == null ? now : command.startAt();
        if (command.endAt() == null || !command.endAt().isAfter(start)) {
            throw new BizException(CommonErrorCode.PARAM_MISSING, "静默结束时间必须晚于开始时间");
        }
        String silenceNo = "SI" + System.currentTimeMillis()
                + UUID.randomUUID().toString().substring(0, 4);
        mapper.insertSilence(silenceNo, command.ruleCode(), command.reason(), command.approver(),
                start, command.endAt(), command.operator());
        return mapper.findSilence(silenceNo);
    }

    @Override
    @Transactional
    public Map<String, Object> revoke(String silenceNo, String operator) {
        if (silenceNo == null || silenceNo.isBlank()) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        if (mapper.revoke(silenceNo, operator, LocalDateTime.now()) == 0) {
            throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION, "静默单不存在或已结束");
        }
        return mapper.findSilence(silenceNo);
    }

    @Override
    public List<Map<String, Object>> list(String ruleCode, String status, int page, int size) {
        int current = Math.max(1, page);
        int limit = Math.min(Math.max(size, 1), 200);
        mapper.expire(LocalDateTime.now());
        return mapper.list(ruleCode, status, (current - 1) * limit, limit);
    }

    @Override
    public boolean isSilenced(String ruleCode, LocalDateTime now) {
        if (ruleCode == null || ruleCode.isBlank()) {
            return false;
        }
        return mapper.countEffective(ruleCode, now == null ? LocalDateTime.now() : now) > 0;
    }

    @Override
    @Transactional
    public int expireDue(LocalDateTime now) {
        return mapper.expire(now == null ? LocalDateTime.now() : now);
    }
}
