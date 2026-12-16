package com.pay.milipay.govern.service.impl;

import com.pay.milipay.common.error.BizException;
import com.pay.milipay.common.error.CommonErrorCode;
import com.pay.milipay.contracts.govern.DualConfirmationApi;
import com.pay.milipay.govern.mapper.DualConfirmationMapper;
import com.pay.milipay.govern.repository.model.DualConfirmationPO;
import com.pay.milipay.govern.service.DualConfirmationService;
import java.time.LocalDateTime;
import java.util.UUID;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 双人确认实现（M07）。
 *
 * <p>硬约束：发起人与确认人必须是不同账号；确认会话不能是发起会话；场景与业务键必须匹配；
 * 确认单 10 分钟过期；已确认的单不能被第二个人重复使用。</p>
 */
@Service
@ConditionalOnProperty(prefix = "pay.govern", name = "enabled", havingValue = "true")
public class DualConfirmationServiceImpl implements DualConfirmationService {

    /** 确认单有效期（分钟）。 */
    private static final int TTL_MINUTES = 10;

    private final DualConfirmationMapper mapper;

    public DualConfirmationServiceImpl(DualConfirmationMapper mapper) {
        this.mapper = mapper;
    }

    @Override
    @Transactional
    public Long initiate(String scene, String bizKey, String operator, String summary) {
        if (isBlank(scene) || isBlank(bizKey) || isBlank(operator)) {
            throw new BizException(CommonErrorCode.PARAM_MISSING, "场景、业务键、发起人必填");
        }
        DualConfirmationPO po = new DualConfirmationPO();
        po.version = 0;
        po.createdAt = LocalDateTime.now();
        po.updatedAt = po.createdAt;
        po.createdBy = operator;
        po.traceId = UUID.randomUUID().toString().replace("-", "");
        po.scene = scene;
        po.bizKey = bizKey;
        po.summary = summary;
        po.initiator = operator;
        po.initiatorSession = currentSessionId();
        po.status = "PENDING";
        po.expireAt = po.createdAt.plusMinutes(TTL_MINUTES);
        mapper.insert(po);
        return po.id;
    }

    @Override
    @Transactional
    public void decide(Long id, String confirmerAccount, String confirmerSessionId, boolean approve) {
        DualConfirmationPO po = require(id);
        if (!"PENDING".equals(po.status)) {
            throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION,
                    "确认单不是待确认状态: " + po.status);
        }
        if (expired(po)) {
            markExpired(po);
            throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION, "确认单已过期");
        }
        if (isBlank(confirmerAccount) || confirmerAccount.equals(po.initiator)) {
            throw new BizException(CommonErrorCode.NO_PERMISSION, "确认人不能与发起人相同");
        }
        if (isBlank(confirmerSessionId)
                || confirmerSessionId.equals(po.initiatorSession)) {
            throw new BizException(CommonErrorCode.NO_PERMISSION, "确认会话不能与发起会话相同");
        }
        po.status = approve ? "APPROVED" : "REJECTED";
        po.confirmer = confirmerAccount;
        po.confirmerSession = confirmerSessionId;
        po.decidedAt = LocalDateTime.now();
        po.updatedAt = po.decidedAt;
        po.updatedBy = confirmerAccount;
        mapper.updateById(po);
    }

    @Override
    public void assertConfirmed(String scene, String bizKey, Long id, String operator) {
        if (id == null) {
            throw new BizException(CommonErrorCode.DUAL_CONFIRM_REQUIRED, "需要双人确认");
        }
        DualConfirmationPO po = require(id);
        if (!scene.equals(po.scene) || !bizKey.equals(po.bizKey)) {
            throw new BizException(CommonErrorCode.DUAL_CONFIRM_REQUIRED,
                    "确认单与本次业务不匹配");
        }
        if (expired(po) && "PENDING".equals(po.status)) {
            markExpired(po);
            throw new BizException(CommonErrorCode.DUAL_CONFIRM_REQUIRED, "确认单已过期");
        }
        if (!"APPROVED".equals(po.status)) {
            throw new BizException(CommonErrorCode.DUAL_CONFIRM_REQUIRED,
                    "确认单未通过: " + po.status);
        }
        if (operator != null && operator.equals(po.confirmer)) {
            throw new BizException(CommonErrorCode.NO_PERMISSION, "确认人与操作人不能相同");
        }
    }

    @Override
    public View detail(Long id) {
        DualConfirmationPO po = require(id);
        return new View(po.id, po.scene, po.bizKey, po.summary, po.initiator, po.status,
                po.confirmer, po.expireAt);
    }

    private DualConfirmationPO require(Long id) {
        if (id == null) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        DualConfirmationPO po = mapper.selectById(id);
        if (po == null) {
            throw new BizException(CommonErrorCode.RESOURCE_NOT_FOUND, "确认单不存在");
        }
        return po;
    }

    private void markExpired(DualConfirmationPO po) {
        po.status = "EXPIRED";
        po.updatedAt = LocalDateTime.now();
        mapper.updateById(po);
    }

    private static boolean expired(DualConfirmationPO po) {
        return po.expireAt != null && po.expireAt.isBefore(LocalDateTime.now());
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }

    /** 发起会话：来自登录态；无上下文（任务/内部）为 null。 */
    private static String currentSessionId() {
        try {
            com.pay.milipay.isolation.security.TokenClaims claims =
                    com.pay.milipay.isolation.security.SecurityContext.claims();
            return claims == null ? null : claims.sessionId();
        } catch (RuntimeException e) {
            return null;
        }
    }
}
