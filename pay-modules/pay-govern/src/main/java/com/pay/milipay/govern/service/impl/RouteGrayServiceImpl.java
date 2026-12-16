package com.pay.milipay.govern.service.impl;

import com.pay.milipay.common.error.BizException;
import com.pay.milipay.common.error.CommonErrorCode;
import com.pay.milipay.govern.domain.release.RouteGrayRelease;
import com.pay.milipay.govern.repository.Query;
import com.pay.milipay.govern.repository.RouteGrayReleaseRepository;
import com.pay.milipay.govern.repository.model.RouteGrayReleasePO;
import com.pay.milipay.govern.service.RouteGrayService;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

/**
 * §8.4（第 2344 行）路由灰度实现。
 *
 * <p>核心是"任何时刻都能退回去"：回退不校验当前档位，只要求有 {@code previousReleaseNo}。
 * 回退后不能直接续放，必须重新 {@code start}（回退说明版本有问题）。</p>
 */
@Service
@ConditionalOnProperty(prefix = "pay.govern", name = "enabled", havingValue = "true")
public class RouteGrayServiceImpl implements RouteGrayService {

    private final RouteGrayReleaseRepository repository;

    public RouteGrayServiceImpl(RouteGrayReleaseRepository repository) {
        this.repository = repository;
    }

    @Override
    public GrayView start(String ruleCode, String spNo, String previousReleaseNo, String operator) {
        if (ruleCode == null || ruleCode.isBlank()) {
            throw new BizException(CommonErrorCode.PARAM_MISSING, "灰度必须指定规则编码");
        }
        // 一键回退的前提是知道退回哪——发起时就要求填，避免出事时才发现没目标
        if (previousReleaseNo == null || previousReleaseNo.isBlank()) {
            throw new BizException(CommonErrorCode.PARAM_MISSING,
                    "发起灰度必须登记回退目标版本，否则无法一键回退（§8.4 第 2344 行）");
        }
        RouteGrayReleasePO po = new RouteGrayReleasePO();
        po.releaseNo = "GR" + System.currentTimeMillis()
                + UUID.randomUUID().toString().substring(0, 4);
        po.ruleCode = ruleCode;
        po.spNo = spNo;
        po.stageBp = RouteGrayRelease.firstStageBp();
        po.status = RouteGrayRelease.Status.RUNNING.name();
        po.previousReleaseNo = previousReleaseNo;
        po.startedAt = LocalDateTime.now();
        po.createdBy = operator == null ? "system" : operator;
        po.traceId = UUID.randomUUID().toString().replace("-", "");
        repository.insert(po);
        return view(po);
    }

    @Override
    public GrayView promote(String releaseNo, int requestedStageBp, String operator) {
        RouteGrayReleasePO po = require(releaseNo);
        RouteGrayRelease.Status status = status(po);
        RouteGrayRelease.assertCanPromoteAfterRollback(status);
        int next = RouteGrayRelease.promote(po.stageBp == null ? 0 : po.stageBp,
                requestedStageBp, status);
        po.stageBp = next;
        if (RouteGrayRelease.completed(next, status)) {
            po.status = RouteGrayRelease.Status.COMPLETED.name();
        }
        po.updatedBy = operator;
        repository.updateById(po);
        return view(po);
    }

    @Override
    public GrayView rollback(String releaseNo, String reason, String operator) {
        RouteGrayReleasePO po = require(releaseNo);
        RouteGrayRelease.Status status = status(po);
        RouteGrayRelease.assertRollbackAllowed(status, po.previousReleaseNo);
        po.status = RouteGrayRelease.Status.ROLLED_BACK.name();
        po.rolledBackAt = LocalDateTime.now();
        po.rollbackReason = reason;
        po.updatedBy = operator;
        repository.updateById(po);
        return view(po);
    }

    @Override
    public GrayView detail(String releaseNo) {
        return view(require(releaseNo));
    }

    @Override
    public List<GrayView> list(String ruleCode, String status) {
        Query<RouteGrayReleasePO> query = new Query<>();
        if (ruleCode != null && !ruleCode.isBlank()) {
            query.eq("rule_code", ruleCode);
        }
        if (status != null && !status.isBlank()) {
            query.eq("status", status);
        }
        return repository.selectList(query.orderByDesc("id"))
                .stream().map(RouteGrayServiceImpl::view).toList();
    }

    private RouteGrayReleasePO require(String releaseNo) {
        if (releaseNo == null || releaseNo.isBlank()) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        RouteGrayReleasePO po = repository.selectOne(new Query<RouteGrayReleasePO>()
                .eq("release_no", releaseNo).last("LIMIT 1"));
        if (po == null) {
            throw new BizException(CommonErrorCode.RESOURCE_NOT_FOUND, "灰度发布不存在");
        }
        return po;
    }

    /** 库中状态字符串转枚举；非法值视为配置缺陷，不猜默认值。 */
    private static RouteGrayRelease.Status status(RouteGrayReleasePO po) {
        try {
            return RouteGrayRelease.Status.valueOf(po.status);
        } catch (RuntimeException e) {
            throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION,
                    "灰度状态非法: " + po.status);
        }
    }

    private static GrayView view(RouteGrayReleasePO po) {
        int stage = po.stageBp == null ? 0 : po.stageBp;
        RouteGrayRelease.Status status = RouteGrayRelease.Status.valueOf(po.status);
        return new GrayView(po.id, po.releaseNo, po.ruleCode, po.spNo, stage, po.status,
                po.previousReleaseNo,
                RouteGrayRelease.rollbackReady(status, po.previousReleaseNo),
                po.startedAt, po.rolledBackAt, po.rollbackReason);
    }
}
