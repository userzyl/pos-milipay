package com.pay.milipay.trade.service.impl;

import com.pay.milipay.trade.repository.Query;
import com.pay.milipay.trade.repository.Update;
import com.pay.milipay.trade.service.*;
import com.pay.milipay.common.api.PageResult;
import com.pay.milipay.trade.repository.model.AbnormalOrderPO;
import com.pay.milipay.trade.repository.AbnormalOrderRepository;
import java.time.LocalDateTime;
import java.util.List;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

/**
 * 异常单三池与 24h 终态（P2-07）：未知/待收敛进入池；到期只落 IGNORED/REGISTERED，
 * 不自动改交易为成功或失败。
 */
@Service
@ConditionalOnProperty(prefix = "pay.trade", name = "enabled", havingValue = "true")
public class AbnormalPoolServiceImpl implements AbnormalPoolService {

    private final AbnormalOrderRepository mapper;

    /** F04：异常退款事件投递（outbox）；未装配时只登记不投递。 */
    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private org.springframework.beans.factory.ObjectProvider<
            com.pay.milipay.contracts.notify.NotifyApi> notifyApiProvider;

    public AbnormalPoolServiceImpl(AbnormalOrderRepository mapper) {
        this.mapper = mapper;
    }

    /** 异常池分页：三池与状态可筛，平台只看不改交易终态。 */
    public PageResult<AbnormalOrderPO> page(String tenantId, String poolType, String status,
                                            int page, int pageSize) {
        int current = Math.max(1, page);
        int size = pageSize < 1 ? PageResult.DEFAULT_PAGE_SIZE
                : Math.min(pageSize, PageResult.MAX_PAGE_SIZE);
        Query<AbnormalOrderPO> query = new Query<>();
        if (tenantId != null && !tenantId.isBlank()) query.eq("tenant_id", tenantId);
        if (poolType != null && !poolType.isBlank()) query.eq("pool_type", poolType);
        if (status != null && !status.isBlank()) query.eq("status", status);
        long total = mapper.selectCount(query);
        query.orderByDesc("id").last("LIMIT " + size + " OFFSET " + (long) (current - 1) * size);
        List<AbnormalOrderPO> list = mapper.selectList(query);
        return PageResult.of(list, total, (long) current * size < total);
    }

    public AbnormalOrderPO open(String payNo, String tenantId, String poolType) {
        return open(payNo, tenantId, poolType, null);
    }

    public AbnormalOrderPO open(String payNo, String tenantId, String poolType,
                                Long channelAmountFen) {
        // P0-B：回调收敛段主体是 systemActAs(tenantId, MERCHANT)，abnormal_order 属
        // TENANT_PRIVATE，闸四要求显式 tenant_id 谓词；pay_no 全局唯一，加谓词不改变去重语义。
        AbnormalOrderPO existing = mapper.selectOne(new Query<AbnormalOrderPO>()
                .eq("tenant_id", tenantId).eq("pay_no", payNo).eq("pool_type", poolType)
                .last("LIMIT 1"));
        if (existing != null) {
            if (existing.channelAmount == null && channelAmountFen != null) {
                existing.channelAmount = channelAmountFen;
                mapper.update(existing, new Update<AbnormalOrderPO>()
                        .eq("id", existing.id).eq("tenant_id", existing.tenantId));
            }
            return existing;
        }
        AbnormalOrderPO po = new AbnormalOrderPO();
        // §9.9.1：异常池记录主键 abnormal_no（AB+时间戳+4 位随机，全局唯一由唯一键兜底）。
        po.abnormalNo = "AB" + System.currentTimeMillis()
                + java.util.UUID.randomUUID().toString().substring(0, 4);
        po.payNo = payNo;
        po.tenantId = tenantId;
        po.poolType = poolType;
        po.channelAmount = channelAmountFen;
        po.firstSeenAt = LocalDateTime.now();
        po.deadlineAt = LocalDateTime.now().plusHours(24);
        po.queryCount = 0;
        po.status = "OPEN";
        mapper.insert(po);
        return po;
    }

    /** 24h 到期只关闭为 IGNORED/REGISTERED，不修改支付单状态。 */
    public int autoCloseExpired(LocalDateTime now) {
        List<AbnormalOrderPO> expired = mapper.selectList(new Query<AbnormalOrderPO>()
                .eq("status", "OPEN").ne("resolution", "REFUND_PENDING").lt("deadline_at", now));
        for (AbnormalOrderPO po : expired) {
            // 00 §2 / 01 G2 / 04 §6.3：满 24h 只能落 RESOLVED + IGNORED，CLOSED 必须显式关闭。
            po.status = "RESOLVED";
            po.resolution = "IGNORED";
            po.reasonCode = "AUTO_TIMEOUT";
            po.closedAt = now;
            mapper.update(po, new Update<AbnormalOrderPO>()
                .eq("id", po.id).eq("tenant_id", po.tenantId));
        }
        return expired.size();
    }

    /**
     * 显式关闭（04 §6.3 / TX-17）：只有人工给出结论后才允许 RESOLVED → CLOSED。
     * 24h 自动任务不得调用本方法，避免把“没人处理”写成“已关闭”。
     */
    public AbnormalOrderPO close(String tenantId, String payNo, String poolType,
                                 String resolution, String reasonCode, String handler) {
        AbnormalOrderPO po = mapper.selectOne(new Query<AbnormalOrderPO>()
                .eq("tenant_id", tenantId).eq("pay_no", payNo).eq("pool_type", poolType)
                .last("LIMIT 1"));
        if (po == null) {
            throw new com.pay.milipay.common.error.BizException(
                    com.pay.milipay.common.error.CommonErrorCode.RESOURCE_NOT_FOUND);
        }
        // 04 §6.3：HANDLING/TRANSFERRED 不是终态，必须先人工给出 RESOLVED 结论才能 CLOSED。
        if (!"RESOLVED".equals(po.status)) {
            throw new com.pay.milipay.common.error.BizException(
                    com.pay.milipay.common.error.CommonErrorCode.ILLEGAL_STATE_TRANSITION,
                    "仅 RESOLVED 的异常单可显式关闭；HANDLING 需先转 RESOLVED");
        }
        po.status = "CLOSED";
        po.resolution = resolution;
        po.reasonCode = reasonCode;
        po.handler = handler;
        po.closedAt = LocalDateTime.now();
        mapper.update(po, new Update<AbnormalOrderPO>()
                .eq("id", po.id).eq("tenant_id", po.tenantId));
        return po;
    }

    /**
     * 人工处置（TRD-03）：把 OPEN/HANDLING 的异常单直接定性，解决“冲突单没人能动”的缺口。
     *
     * <p>动作边界：
     * <ul>
     *   <li>KEEP_PAID / WRITE_OFF 只允许 STATUS_CONFLICT 池——这两种结论都假定渠道与本地终态冲突；</li>
     *   <li>KEEP_PAID 与 WRITE_OFF 直接结案（人工结论即终态），REFUND_PENDING 只到 RESOLVED，等退款流程回写；</li>
     *   <li>已 CLOSED 的异常单不可重复处置，防止覆盖首次结论。</li>
     * </ul>
     * 24h 自动任务不调用本方法。
     */
    public AbnormalOrderPO dispose(String tenantId, String payNo, String poolType,
                                   Disposition disposition, String reasonCode, String handler) {
        if (isBlank(tenantId) || isBlank(payNo) || isBlank(poolType) || disposition == null
                || isBlank(reasonCode) || isBlank(handler)) {
            throw new com.pay.milipay.common.error.BizException(
                    com.pay.milipay.common.error.CommonErrorCode.PARAM_MISSING,
                    "处置需要租户、支付单号、池类型、动作、原因码与操作人");
        }
        AbnormalOrderPO po = mapper.selectOne(new Query<AbnormalOrderPO>()
                .eq("tenant_id", tenantId).eq("pay_no", payNo).eq("pool_type", poolType)
                .last("LIMIT 1"));
        if (po == null) {
            throw new com.pay.milipay.common.error.BizException(
                    com.pay.milipay.common.error.CommonErrorCode.RESOURCE_NOT_FOUND);
        }
        if ("CLOSED".equals(po.status)) {
            throw new com.pay.milipay.common.error.BizException(
                    com.pay.milipay.common.error.CommonErrorCode.ILLEGAL_STATE_TRANSITION,
                    "异常单已结案，不可重复处置");
        }
        if ((disposition == Disposition.KEEP_PAID || disposition == Disposition.WRITE_OFF)
                && !"STATUS_CONFLICT".equals(po.poolType)) {
            throw new com.pay.milipay.common.error.BizException(
                    com.pay.milipay.common.error.CommonErrorCode.ILLEGAL_STATE_TRANSITION,
                    "该处置动作仅适用于 STATUS_CONFLICT 池: " + po.poolType);
        }
        po.resolution = disposition.name();
        po.reasonCode = reasonCode;
        po.handler = handler;
        if (disposition == Disposition.REFUND_PENDING) {
            po.status = "RESOLVED";
            po.closedAt = null;
        } else {
            po.status = "CLOSED";
            po.closedAt = LocalDateTime.now();
        }
        mapper.update(po, new Update<AbnormalOrderPO>()
                .eq("id", po.id).eq("tenant_id", po.tenantId));
        if (disposition == Disposition.REFUND_PENDING) {
            publishRefundRequired(po);
        }
        return po;
    }

    /**
     * F04 / 裁决 9：处置为 REFUND_PENDING 后投递异常退款事件；
     * 由 pay-reverse 的 T-20 先补记渠道入账、再创建系统退款单。
     */
    private void publishRefundRequired(AbnormalOrderPO po) {
        if (po.channelAmount == null || po.channelAmount <= 0) {
            return;
        }
        com.pay.milipay.contracts.notify.NotifyApi api =
                notifyApiProvider == null ? null : notifyApiProvider.getIfAvailable();
        if (api == null) {
            return;
        }
        try {
            String payload;
            try {
                payload = new com.fasterxml.jackson.databind.ObjectMapper().writeValueAsString(
                        java.util.Map.of(
                                "schema_version", "1.0",
                                "tenantId", po.tenantId,
                                "payNo", po.payNo,
                                "poolType", po.poolType,
                                "channelAmountFen", po.channelAmount,
                                "handler", po.handler == null ? "SYSTEM" : po.handler));
            } catch (com.fasterxml.jackson.core.JsonProcessingException e) {
                throw new IllegalStateException("cannot serialize abnormal refund event", e);
            }
            api.publish(new com.pay.milipay.contracts.notify.NotifyApi.NotifyEvent(
                    po.tenantId, "ABNORMAL_ORDER", po.payNo, "abnormal.refund.required", payload));
        } catch (RuntimeException e) {
            org.slf4j.LoggerFactory.getLogger(AbnormalPoolServiceImpl.class)
                    .warn("abnormal refund event publish failed payNo={}", po.payNo, e);
        }
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }

    /**
     * S06：关单/撤销失败计数。池单 {@code PAY_CLOSE_FAIL} 的 query_count 即失败次数；
     * 超过 {@link AbnormalPoolService#CLOSE_RETRY_LIMIT} 后自动任务跳过，等人工处置。
     */
    @Override
    public int bumpCloseFailure(String tenantId, String payNo, String failReason) {
        if (isBlank(tenantId) || isBlank(payNo)) {
            return 0;
        }
        // 复用 open 的 tenant_id 谓词与去重语义；P0-B：主体可能为受限角色，必须带租户谓词。
        AbnormalOrderPO po = open(payNo, tenantId, "PAY_CLOSE_FAIL");
        po.queryCount = (po.queryCount == null ? 0 : po.queryCount) + 1;
        if (failReason != null && !failReason.isBlank()) {
            po.reasonCode = failReason.length() > 200 ? failReason.substring(0, 200) : failReason;
        }
        mapper.update(po, new Update<AbnormalOrderPO>()
                .eq("id", po.id).eq("tenant_id", po.tenantId));
        return po.queryCount;
    }

    @Override
    public boolean closeRetryExhausted(String tenantId, String payNo) {
        if (isBlank(tenantId) || isBlank(payNo)) {
            return false;
        }
        AbnormalOrderPO po = mapper.selectOne(new Query<AbnormalOrderPO>()
                .eq("tenant_id", tenantId).eq("pay_no", payNo).eq("pool_type", "PAY_CLOSE_FAIL")
                .last("LIMIT 1"));
        return po != null && po.queryCount != null
                && po.queryCount >= AbnormalPoolService.CLOSE_RETRY_LIMIT;
    }
}
