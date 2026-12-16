package com.pay.milipay.settle.service.impl;

import com.pay.milipay.common.error.BizException;
import com.pay.milipay.common.error.CommonErrorCode;
import com.pay.milipay.contracts.recon.PriceTaxCheckApi;
import com.pay.milipay.settle.repository.InvoiceRepository;
import com.pay.milipay.settle.repository.Query;
import com.pay.milipay.settle.repository.SettleOrderRepository;
import com.pay.milipay.settle.repository.Update;
import com.pay.milipay.settle.repository.model.InvoicePO;
import com.pay.milipay.settle.repository.model.SettleOrderPO;
import com.pay.milipay.settle.service.InvoiceService;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 发票服务实现：蓝票"申请 → 审核 → 开具 → 交付"流程 + 红冲。
 *
 * <p>申请以 requestNo 幂等（同一请求号重复提交返回原单或冲突）；
 * 锁定账期结算单后校验可开票额度，税额经 {@link PriceTaxCheckApi} 登记。</p>
 */
@Service
@ConditionalOnProperty(prefix = "pay.settle", name = "enabled", havingValue = "true")
public class InvoiceServiceImpl implements InvoiceService {

    private final InvoiceRepository mapper;
    private final SettleOrderRepository settleOrderMapper;

    @Autowired(required = false)
    private PriceTaxCheckApi priceTaxCheckApi;

    public InvoiceServiceImpl(InvoiceRepository mapper, SettleOrderRepository settleOrderMapper) {
        this.mapper = mapper;
        this.settleOrderMapper = settleOrderMapper;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public InvoicePO apply(String tenantId, String scope, String period, long amount,
                           int taxRateBp, String buyerName, String requestNo) {
        validate(tenantId, amount, taxRateBp, buyerName);
        if (period == null || period.isBlank()) {
            throw new BizException(CommonErrorCode.PARAM_MISSING, "发票申请必须指定账期");
        }
        String key = normalizeRequestNo(requestNo);
        if (key != null) {
            InvoicePO prechecked = mapper.selectOne(new Query<InvoicePO>()
                    .eq("tenant_id", tenantId).eq("request_no", key).last("LIMIT 1"));
            if (prechecked != null) {
                return requireSameOrConflict(prechecked, tenantId, scope, period, amount, taxRateBp, buyerName);
            }
        }
        List<SettleOrderPO> orders = lockSettlementPeriod(tenantId, period);
        if (key != null) {
            InvoicePO locked = mapper.selectOne(new Query<InvoicePO>()
                    .eq("tenant_id", tenantId).eq("request_no", key).last("FOR UPDATE"));
            if (locked != null) {
                return requireSameOrConflict(locked, tenantId, scope, period, amount, taxRateBp, buyerName);
            }
        }
        requireAvailable(tenantId, period, amount, orders);
        InvoicePO po = build(tenantId, "BLUE", null, scope, period, amount, taxRateBp, buyerName);
        po.requestNo = key;
        po.status = "APPLIED";
        po.requestedAt = LocalDateTime.now();
        po.issuedAt = null;
        try {
            mapper.insert(po);
        } catch (DuplicateKeyException duplicate) {
            InvoicePO existing = key == null ? null : mapper.selectOne(new Query<InvoicePO>()
                    .eq("tenant_id", tenantId).eq("request_no", key).last("FOR UPDATE"));
            if (existing != null) {
                return requireSameOrConflict(existing, tenantId, scope, period, amount, taxRateBp, buyerName);
            }
            throw duplicate;
        }
        return po;
    }

    private static InvoicePO requireSameOrConflict(InvoicePO existing, String tenantId, String scope,
                                                   String period, long amount, int taxRateBp, String buyerName) {
        if (sameRequest(existing, tenantId, scope, period, amount, taxRateBp, buyerName)) {
            return existing;
        }
        throw new BizException(CommonErrorCode.PAY_IDEMPOTENT_CONFLICT);
    }

    private static String normalizeRequestNo(String requestNo) {
        if (requestNo == null || requestNo.isBlank()) {
            return null;
        }
        String trimmed = requestNo.trim();
        if (trimmed.length() > 64) {
            throw new BizException(CommonErrorCode.PARAM_MISSING, "requestNo 长度不能超过 64");
        }
        return trimmed;
    }

    private static boolean sameRequest(InvoicePO existing, String tenantId, String scope, String period,
                                       long amount, int taxRateBp, String buyerName) {
        return "BLUE".equals(existing.invoiceType)
                && Objects.equals(tenantId, existing.tenantId)
                && Objects.equals(scope, existing.scope)
                && Objects.equals(period, existing.period)
                && existing.amount != null && existing.amount == amount
                && existing.taxRateBp != null && existing.taxRateBp == taxRateBp
                && Objects.equals(buyerName, existing.buyerName);
    }

    @Override
    public InvoicePO issue(String tenantId, String type, String originNo, String scope, String period,
                           long amount, int taxRateBp, String buyerName) {
        if ("RED".equals(type)) {
            validate(tenantId, amount, taxRateBp, buyerName);
            if (originNo == null) {
                throw new BizException(CommonErrorCode.PARAM_MISSING, "红票必须引用原票");
            }
            InvoicePO origin = mapper.selectOne(new Query<InvoicePO>()
                    .eq("tenant_id", tenantId).eq("invoice_no", originNo).last("LIMIT 1"));
            if (origin == null || !"ISSUED".equals(origin.status) && !"DELIVERED".equals(origin.status)) {
                throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION, "原票不可红冲");
            }
            if (origin.amount != amount) {
                throw new BizException(CommonErrorCode.AMOUNT_INVALID, "红票金额必须等于原票");
            }
            origin.status = "RED_FLUSHED";
            mapper.update(origin, new Update<InvoicePO>().eq("id", origin.id).eq("tenant_id", origin.tenantId));
            InvoicePO red = build(tenantId, "RED", originNo, scope, origin.period, amount, taxRateBp, buyerName);
            red.status = "ISSUED";
            red.issuedAt = LocalDateTime.now();
            mapper.insert(red);
            recordTax(red);
            return red;
        }
        if ("BLUE".equals(type)) {
            throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION, "蓝票须先申请后审核开具");
        }
        throw new BizException(CommonErrorCode.PARAM_MISSING, "发票类型非法: " + type);
    }

    /**
     * 审核：申请态 → 审核通过/驳回。
     *
     * <p>审核态只能通过或驳回，<b>不可改金额</b>——本方法没有金额参数，从接口层就杜绝。
     * 通过后进入 APPROVED，开具由 {@link #issueApplied} 执行；驳回落 VOIDED 并留审核意见。</p>
     */
    @Override
    public InvoicePO review(String tenantId, String invoiceNo, boolean approved,
                            String remark, String reviewer) {
        InvoicePO po = require(tenantId, invoiceNo);
        if (!"APPLIED".equals(po.status) && !"APPROVING".equals(po.status)) {
            throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION,
                    "仅申请/审核中的发票可审核，当前: " + po.status);
        }
        po.reviewRemark = remark;
        if (approved) {
            po.status = "APPROVED";
            po.approvedAt = LocalDateTime.now();
            po.approvedBy = reviewer;
        } else {
            po.status = "VOIDED";
            po.voidedAt = LocalDateTime.now();
            po.voidReason = remark == null || remark.isBlank() ? "REVIEW_REJECTED" : remark;
        }
        mapper.update(po, new Update<InvoicePO>().eq("id", po.id).eq("tenant_id", po.tenantId));
        return po;
    }

    @Override
    public InvoicePO issueApplied(String tenantId, String invoiceNo) {
        InvoicePO po = require(tenantId, invoiceNo);
        if (!"APPLIED".equals(po.status) && !"APPROVING".equals(po.status)
                && !"APPROVED".equals(po.status)) {
            throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION, "发票当前状态不可开具");
        }
        po.status = "ISSUED";
        po.issuedAt = LocalDateTime.now();
        mapper.update(po, new Update<InvoicePO>().eq("id", po.id).eq("tenant_id", po.tenantId));
        recordTax(po);
        return po;
    }

    @Override
    public InvoicePO voidInvoice(String tenantId, String invoiceNo, String reason, String operator) {
        InvoicePO po = require(tenantId, invoiceNo);
        if ("DELIVERED".equals(po.status)) {
            throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION,
                    "已交付发票不能作废，只能红冲后重开");
        }
        if ("VOIDED".equals(po.status) || "RED_FLUSHED".equals(po.status)) {
            throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION,
                    "发票已作废/已红冲，不能重复作废");
        }
        LocalDateTime basis = po.requestedAt != null ? po.requestedAt
                : (po.issuedAt != null ? po.issuedAt : po.createdAt);
        if (basis == null || basis.getYear() != LocalDateTime.now().getYear()
                || basis.getMonthValue() != LocalDateTime.now().getMonthValue()) {
            throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION,
                    "作废仅限当月未交付发票");
        }
        po.status = "VOIDED";
        po.voidedAt = LocalDateTime.now();
        po.voidReason = reason == null || reason.isBlank() ? "MANUAL_VOID" : reason;
        po.updatedBy = operator;
        mapper.update(po, new Update<InvoicePO>().eq("id", po.id).eq("tenant_id", po.tenantId));
        return po;
    }

    /**
     * §11.5 价税巡检四项：
     * ① 含税 = 不含税 + 税额（恒等式，等价校验税额计算）；
     * ② 税率与类目匹配（允许税率集合 + scope 白名单）；
     * ③ 历史单据税率未被改写（红票税率必须等于原票）；
     * ④ 发票金额与结算金额一致（本账期有效蓝票合计不得超过账期应结净额）。
     */
    @Override
    public int inspectPeriod(String tenantId, String period) {
        requireTenant(tenantId);
        if (period == null || period.isBlank()) {
            throw new BizException(CommonErrorCode.PARAM_MISSING, "价税巡检必须指定账期");
        }
        if (priceTaxCheckApi == null) {
            throw new BizException(CommonErrorCode.DEPENDENCY_UNAVAILABLE,
                    "价税巡检服务不可用");
        }
        List<InvoicePO> invoices = mapper.selectList(new Query<InvoicePO>()
                .eq("tenant_id", tenantId).eq("period", period).orderByAsc("id"));
        List<SettleOrderPO> orders = settleOrderMapper.selectList(new Query<SettleOrderPO>()
                .eq("tenant_id", tenantId).eq("period", period));
        long settleNet = orders.stream().mapToLong(o -> o.net == null ? 0 : o.net).sum();
        java.util.Set<Integer> allowedRates = java.util.Set.of(0, 300, 600, 900, 1300);
        java.util.Set<String> allowedScopes = java.util.Set.of("SERVICE_FEE", "TECHNICAL_SERVICE");
        int failures = 0;
        long blueTotal = 0L;
        for (InvoicePO po : invoices) {
            if ("BLUE".equals(po.invoiceType) && !"VOIDED".equals(po.status)
                    && !"RED_FLUSHED".equals(po.status)) {
                blueTotal += po.amount == null ? 0 : po.amount;
            }
            long expectedTax = tax(po.amount == null ? 0 : po.amount,
                    po.taxRateBp == null ? 0 : po.taxRateBp);
            long actualTax = po.taxAmount == null ? 0 : po.taxAmount;
            failures += record(tenantId, period, "INVOICE_IDENTITY", po.invoiceNo,
                    expectedTax, actualTax);
            int rateOk = po.taxRateBp != null && allowedRates.contains(po.taxRateBp)
                    && po.scope != null && allowedScopes.contains(po.scope) ? 1 : 0;
            failures += record(tenantId, period, "INVOICE_RATE_CATEGORY", po.invoiceNo, 1, rateOk);
            if ("RED".equals(po.invoiceType)) {
                InvoicePO origin = mapper.selectOne(new Query<InvoicePO>()
                        .eq("tenant_id", tenantId)
                        .eq("invoice_no", po.originInvoiceNo).last("LIMIT 1"));
                int unchanged = origin != null
                        && java.util.Objects.equals(origin.taxRateBp, po.taxRateBp) ? 1 : 0;
                failures += record(tenantId, period, "INVOICE_HISTORY_RATE", po.invoiceNo,
                        1, unchanged);
            }
        }
        failures += record(tenantId, period, "INVOICE_SETTLE_MATCH", "PERIOD:" + period,
                settleNet, blueTotal);
        return failures;
    }

    /** 记一条巡检并返回是否失败（0=通过，1=失败）。 */
    private int record(String tenantId, String period, String checkType, String billNo,
                       long expected, long actual) {
        priceTaxCheckApi.record(tenantId, period, checkType, billNo, expected, actual);
        return expected == actual ? 0 : 1;
    }

    @Override
    public InvoicePO deliver(String tenantId, String invoiceNo) {
        InvoicePO po = require(tenantId, invoiceNo);
        if (!"ISSUED".equals(po.status)) {
            throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION, "发票不可交付");
        }
        po.status = "DELIVERED";
        po.deliveredAt = LocalDateTime.now();
        mapper.update(po, new Update<InvoicePO>().eq("id", po.id).eq("tenant_id", po.tenantId));
        return po;
    }

    @Override
    public InvoicePO detail(String tenantId, String invoiceNo) {
        return require(tenantId, invoiceNo);
    }

    @Override
    public List<InvoicePO> list(String tenantId) {
        requireTenant(tenantId);
        return mapper.selectList(new Query<InvoicePO>().eq("tenant_id", tenantId).orderByDesc("id"));
    }

    @Override
    public List<InvoicePO> listAll() {
        return mapper.selectList(new Query<InvoicePO>().orderByDesc("id"));
    }

    private InvoicePO build(String tenantId, String type, String originNo, String scope, String period,
                            long amount, int taxRateBp, String buyerName) {
        InvoicePO po = new InvoicePO();
        po.invoiceNo = "IV" + System.currentTimeMillis() + UUID.randomUUID().toString().substring(0, 4);
        po.tenantId = tenantId;
        po.invoiceType = type;
        po.originInvoiceNo = originNo;
        po.scope = scope;
        po.period = period;
        po.amount = amount;
        po.taxRateBp = taxRateBp;
        po.taxAmount = tax(amount, taxRateBp);
        po.buyerName = buyerName;
        return po;
    }

    private void recordTax(InvoicePO po) {
        if (priceTaxCheckApi == null || po == null || po.invoiceNo == null) {
            return;
        }
        long expected = tax(po.amount == null ? 0 : po.amount, po.taxRateBp == null ? 0 : po.taxRateBp);
        priceTaxCheckApi.record(po.tenantId, po.period, "INVOICE", po.invoiceNo, expected,
                po.taxAmount == null ? 0 : po.taxAmount);
    }

    private List<SettleOrderPO> lockSettlementPeriod(String tenantId, String period) {
        List<SettleOrderPO> orders = settleOrderMapper.selectList(new Query<SettleOrderPO>()
                .eq("tenant_id", tenantId).eq("period", period).orderByAsc("id").last("FOR UPDATE"));
        if (orders.isEmpty()) {
            throw new BizException(CommonErrorCode.RESOURCE_NOT_FOUND, "账期无结算单，不能申请发票");
        }
        return orders;
    }

    private void requireAvailable(String tenantId, String period, long amount, List<SettleOrderPO> orders) {
        long net = orders.stream().mapToLong(o -> o.net == null ? 0 : o.net).sum();
        List<InvoicePO> occupied = mapper.selectList(new Query<InvoicePO>()
                .eq("tenant_id", tenantId).eq("period", period).eq("invoice_type", "BLUE")
                .in("status", "APPLIED", "APPROVING", "ISSUED", "DELIVERED").last("FOR UPDATE"));
        long used = occupied.stream().mapToLong(i -> i.amount == null ? 0 : i.amount).sum();
        long available = net - used;
        if (available <= 0 || amount > available) {
            throw new BizException(CommonErrorCode.AMOUNT_EXCEEDED, "申请金额超过账期可开票金额");
        }
    }

    private static void validate(String tenantId, long amount, int taxRateBp, String buyerName) {
        requireTenant(tenantId);
        if (amount <= 0 || taxRateBp < 0 || taxRateBp > 10000 || buyerName == null) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
    }

    private static void requireTenant(String tenantId) {
        if (tenantId == null || tenantId.isBlank()) {
            throw new BizException(CommonErrorCode.PARAM_MISSING, "缺少租户，拒绝跨租户查询");
        }
    }

    private InvoicePO require(String tenantId, String no) {
        requireTenant(tenantId);
        InvoicePO po = mapper.selectOne(new Query<InvoicePO>()
                .eq("tenant_id", tenantId).eq("invoice_no", no).last("LIMIT 1"));
        if (po == null) {
            throw new BizException(CommonErrorCode.RESOURCE_NOT_FOUND);
        }
        return po;
    }

    static long tax(long amountInclTax, int rateBp) {
        long denominator = 10000L + rateBp;
        long numerator = Math.multiplyExact(amountInclTax, rateBp);
        return (numerator + denominator / 2) / denominator;
    }
}
