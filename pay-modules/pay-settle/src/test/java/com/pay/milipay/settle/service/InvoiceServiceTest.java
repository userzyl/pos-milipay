package com.pay.milipay.settle.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.pay.milipay.common.error.BizException;
import com.pay.milipay.settle.repository.InvoiceRepository;
import com.pay.milipay.settle.repository.SettleOrderRepository;
import com.pay.milipay.settle.repository.model.InvoicePO;
import com.pay.milipay.settle.repository.model.SettleOrderPO;
import com.pay.milipay.settle.service.impl.InvoiceServiceImpl;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

/** B3B-P2-1/P2-2/P3-7：账期、申请态、审核开具与 tenant fail-closed。 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class InvoiceServiceTest {

    @Mock private InvoiceRepository mapper;
    @Mock private SettleOrderRepository settleOrderMapper;

    private InvoiceService service() {
        return new InvoiceServiceImpl(mapper, settleOrderMapper);
    }

    @Test
    void blue_application_is_applied_with_period_and_inclusive_tax() {
        when(settleOrderMapper.selectList(any())).thenReturn(List.of(settleOrder("202612", 10000L)));

        InvoicePO po = service().apply("T1", "SERVICE_FEE", "202612", 1060, 600, "Buyer", null);

        assertThat(po.status).isEqualTo("APPLIED");
        assertThat(po.period).isEqualTo("202612");
        assertThat(po.issuedAt).isNull();
        assertThat(po.taxAmount).isEqualTo(60); // 1060 * 600 / 10600
        verify(mapper).insert(any(InvoicePO.class));
    }

    @Test
    void application_without_settlement_period_is_rejected() {
        when(settleOrderMapper.selectList(any())).thenReturn(List.of());
        assertThatThrownBy(() -> service().apply("T1", "SERVICE_FEE", "202612", 100, 600, "B", null))
                .isInstanceOfSatisfying(BizException.class,
                        e -> assertThat(e.errorCode().code()).isEqualTo("70300002"));
    }

    @Test
    void application_amount_cannot_exceed_period_net() {
        when(settleOrderMapper.selectList(any())).thenReturn(List.of(settleOrder("202612", 100L)));
        assertThatThrownBy(() -> service().apply("T1", "SERVICE_FEE", "202612", 101, 600, "B", null))
                .isInstanceOfSatisfying(BizException.class,
                        e -> assertThat(e.errorCode().code()).isEqualTo("10100003"));
    }

    @Test
    void blue_invoice_cannot_be_issued_directly() {
        assertThatThrownBy(() -> service().issue("T1", "BLUE", null, "SERVICE_FEE", "202612",
                100, 600, "B"))
                .isInstanceOfSatisfying(BizException.class,
                        e -> assertThat(e.errorCode().code()).isEqualTo("10500002"));
    }

    @Test
    void red_invoice_requires_origin_and_equal_amount() {
        InvoiceService service = service();
        assertThatThrownBy(() -> service.issue("T1", "RED", null, null, null, 100, 600, "B"))
                .isInstanceOf(BizException.class);
        InvoicePO origin = new InvoicePO();
        origin.invoiceNo = "IV1";
        origin.tenantId = "T1";
        origin.amount = 100L;
        origin.period = "202612";
        origin.status = "ISSUED";
        when(mapper.selectOne(any())).thenReturn(origin);
        assertThatThrownBy(() -> service.issue("T1", "RED", "IV1", null, null, 90, 600, "B"))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("金额");
    }

    @Test
    void red_invoice_marks_origin_flushed_and_copies_period() {
        InvoicePO origin = new InvoicePO();
        origin.invoiceNo = "IV1";
        origin.tenantId = "T1";
        origin.amount = 100L;
        origin.period = "202612";
        origin.status = "ISSUED";
        when(mapper.selectOne(any())).thenReturn(origin);

        InvoicePO red = service().issue("T1", "RED", "IV1", null, null, 100, 600, "B");

        assertThat(origin.status).isEqualTo("RED_FLUSHED");
        assertThat(red.period).isEqualTo("202612");
        assertThat(red.status).isEqualTo("ISSUED");
        verify(mapper).insert(any(InvoicePO.class));
    }

    @Test
    void applied_invoice_can_be_issued_after_review() {
        InvoicePO po = new InvoicePO();
        po.invoiceNo = "IV1";
        po.tenantId = "T1";
        po.status = "APPLIED";
        when(mapper.selectOne(any())).thenReturn(po);

        InvoicePO issued = service().issueApplied("T1", "IV1");

        assertThat(issued.status).isEqualTo("ISSUED");
        assertThat(issued.issuedAt).isNotNull();
    }

    @Test
    void issuing_invoice_records_price_tax_check() {
        InvoicePO po = new InvoicePO();
        po.invoiceNo = "IV1";
        po.tenantId = "T1";
        po.period = "202612";
        po.amount = 10000L;
        po.taxRateBp = 600;
        po.taxAmount = 566L;
        po.status = "APPLIED";
        when(mapper.selectOne(any())).thenReturn(po);
        InvoiceService s = service();
        com.pay.milipay.contracts.recon.PriceTaxCheckApi taxApi =
                org.mockito.Mockito.mock(com.pay.milipay.contracts.recon.PriceTaxCheckApi.class);
        org.springframework.test.util.ReflectionTestUtils.setField(s, "priceTaxCheckApi", taxApi);

        s.issueApplied("T1", "IV1");

        org.mockito.Mockito.verify(taxApi).record("T1", "202612", "INVOICE", "IV1", 566L, 566L);
    }

    @Test
    void list_rejects_blank_tenant_and_listAll_is_platform_only() {
        assertThatThrownBy(() -> service().list(null))
                .isInstanceOfSatisfying(BizException.class,
                        e -> assertThat(e.errorCode().code()).isEqualTo("10100001"));
        when(mapper.selectList(any())).thenReturn(List.of());
        assertThat(service().listAll()).isEmpty();
    }

    @Test
    void same_request_no_returns_existing_application_without_insert() {
        InvoicePO existing = fullyMatchingExisting();
        when(mapper.selectOne(any())).thenReturn(existing);

        InvoicePO result = service().apply("T1", "SERVICE_FEE", "202612", 1000, 600, "B", "REQ-1");

        assertThat(result.invoiceNo).isEqualTo("IV1");
        org.mockito.Mockito.verify(mapper, org.mockito.Mockito.never()).insert(any());
    }

    @Test
    void same_request_no_with_different_business_fields_is_idempotency_conflict() {
        InvoicePO existing = fullyMatchingExisting();
        when(mapper.selectOne(any())).thenReturn(existing);

        assertThatThrownBy(() -> service().apply("T1", "SERVICE_FEE", "202612", 1200, 600, "B", "REQ-1"))
                .isInstanceOfSatisfying(BizException.class,
                        e -> assertThat(e.errorCode().code()).isEqualTo("10200008"));
        assertThatThrownBy(() -> service().apply("T1", "SERVICE_FEE", "202612", 1000, 500, "B", "REQ-1"))
                .isInstanceOfSatisfying(BizException.class,
                        e -> assertThat(e.errorCode().code()).isEqualTo("10200008"));
        assertThatThrownBy(() -> service().apply("T1", "TECHNICAL_SERVICE", "202612", 1000, 600, "B", "REQ-1"))
                .isInstanceOfSatisfying(BizException.class,
                        e -> assertThat(e.errorCode().code()).isEqualTo("10200008"));
        assertThatThrownBy(() -> service().apply("T1", "SERVICE_FEE", "202612", 1000, 600, "Other", "REQ-1"))
                .isInstanceOfSatisfying(BizException.class,
                        e -> assertThat(e.errorCode().code()).isEqualTo("10200008"));
    }

    @Test
    void blank_request_no_is_treated_as_absent_and_too_long_is_rejected() {
        when(settleOrderMapper.selectList(any())).thenReturn(List.of(settleOrder("202612", 10000L)));
        when(mapper.selectList(any())).thenReturn(List.of());

        InvoicePO created = service().apply("T1", "SERVICE_FEE", "202612", 1000, 600, "B", "   ");
        assertThat(created.requestNo).isNull();

        String tooLong = "R".repeat(65);
        assertThatThrownBy(() -> service().apply("T1", "SERVICE_FEE", "202612", 1000, 600, "B", tooLong))
                .isInstanceOfSatisfying(BizException.class,
                        e -> assertThat(e.errorCode().code()).isEqualTo("10100001"));
    }

    @Test
    void applyLocksSettlementPeriodAndOccupiedInvoicesInsideTransaction() throws Exception {
        when(settleOrderMapper.selectList(any())).thenReturn(List.of(settleOrder("202612", 10000L)));
        when(mapper.selectList(any())).thenReturn(List.of());
        service().apply("T1", "SERVICE_FEE", "202612", 1000, 600, "B", null);

        ArgumentCaptor<com.pay.milipay.settle.repository.Query> settleCaptor =
                ArgumentCaptor.forClass(com.pay.milipay.settle.repository.Query.class);
        org.mockito.Mockito.verify(settleOrderMapper).selectList(settleCaptor.capture());
        assertThat(settleCaptor.getValue().getSqlSegment())
                .contains("tenant_id", "period", "FOR UPDATE");

        ArgumentCaptor<com.pay.milipay.settle.repository.Query> invoiceCaptor =
                ArgumentCaptor.forClass(com.pay.milipay.settle.repository.Query.class);
        org.mockito.Mockito.verify(mapper).selectList(invoiceCaptor.capture());
        assertThat(invoiceCaptor.getValue().getSqlSegment())
                .contains("invoice_type", "status", "FOR UPDATE");
        assertThat(InvoiceServiceImpl.class.getMethod("apply", String.class, String.class,
                        String.class, long.class, int.class, String.class, String.class)
                .isAnnotationPresent(org.springframework.transaction.annotation.Transactional.class))
                .isTrue();
    }

    @Test
    void concurrent_same_request_no_waiter_rechecks_with_lock_after_acquiring_period_lock() {
        InvoicePO existing = fullyMatchingExisting();
        // 预查（锁前）看不到未提交的 T1；拿到账期锁后锁定读命中 T1 已提交申请。
        when(mapper.selectOne(any())).thenReturn(null, existing);
        when(settleOrderMapper.selectList(any())).thenReturn(List.of(settleOrder("202612", 10000L)));
        when(mapper.selectList(any())).thenReturn(List.of());

        InvoicePO result = service().apply("T1", "SERVICE_FEE", "202612", 1000, 600, "B", "REQ-1");

        assertThat(result.invoiceNo).isEqualTo("IV1");
        org.mockito.Mockito.verify(mapper, org.mockito.Mockito.never()).insert(any());
        ArgumentCaptor<com.pay.milipay.settle.repository.Query> captor =
                ArgumentCaptor.forClass(com.pay.milipay.settle.repository.Query.class);
        org.mockito.Mockito.verify(mapper, org.mockito.Mockito.times(2)).selectOne(captor.capture());
        assertThat(captor.getAllValues().get(0).getSqlSegment()).doesNotContain("FOR UPDATE");
        assertThat(captor.getAllValues().get(1).getSqlSegment())
                .contains("request_no", "FOR UPDATE");
    }

    @Test
    void duplicate_key_catch_rechecks_with_lock_and_returns_existing_instead_of_500() {
        InvoicePO existing = fullyMatchingExisting();
        // 预查 null → 锁内重查 null → 插入撞唯一键 → catch 锁定读看到 T1。
        when(mapper.selectOne(any())).thenReturn(null, null, existing);
        when(settleOrderMapper.selectList(any())).thenReturn(List.of(settleOrder("202612", 10000L)));
        when(mapper.selectList(any())).thenReturn(List.of());
        when(mapper.insert(any())).thenThrow(new org.springframework.dao.DuplicateKeyException("dup"));

        InvoicePO result = service().apply("T1", "SERVICE_FEE", "202612", 1000, 600, "B", "REQ-1");

        assertThat(result.invoiceNo).isEqualTo("IV1");
        ArgumentCaptor<com.pay.milipay.settle.repository.Query> captor =
                ArgumentCaptor.forClass(com.pay.milipay.settle.repository.Query.class);
        org.mockito.Mockito.verify(mapper, org.mockito.Mockito.times(3)).selectOne(captor.capture());
        assertThat(captor.getAllValues().get(2).getSqlSegment())
                .contains("request_no", "FOR UPDATE");
    }

    @Test
    void lock_recheck_with_different_fields_returns_idempotency_conflict() {
        InvoicePO existing = fullyMatchingExisting();
        existing.buyerName = "Other";
        when(mapper.selectOne(any())).thenReturn(null, existing);
        when(settleOrderMapper.selectList(any())).thenReturn(List.of(settleOrder("202612", 10000L)));

        assertThatThrownBy(() -> service().apply("T1", "SERVICE_FEE", "202612", 1000, 600, "B", "REQ-1"))
                .isInstanceOfSatisfying(BizException.class,
                        e -> assertThat(e.errorCode().code()).isEqualTo("10200008"));
        org.mockito.Mockito.verify(mapper, org.mockito.Mockito.never()).insert(any());
    }

    @Test
    void cumulative_used_amount_reduces_period_available() {
        when(settleOrderMapper.selectList(any())).thenReturn(List.of(settleOrder("202612", 10000L)));
        InvoicePO occupied = new InvoicePO();
        occupied.tenantId = "T1";
        occupied.period = "202612";
        occupied.invoiceType = "BLUE";
        occupied.amount = 6000L;
        occupied.status = "ISSUED";
        when(mapper.selectList(any())).thenReturn(List.of(occupied));

        assertThatThrownBy(() -> service().apply("T1", "SERVICE_FEE", "202612", 5000, 600, "B", null))
                .isInstanceOfSatisfying(BizException.class,
                        e -> assertThat(e.errorCode().code()).isEqualTo("10100003"));
    }

    private static InvoicePO fullyMatchingExisting() {
        InvoicePO existing = new InvoicePO();
        existing.invoiceNo = "IV1";
        existing.tenantId = "T1";
        existing.invoiceType = "BLUE";
        existing.scope = "SERVICE_FEE";
        existing.period = "202612";
        existing.amount = 1000L;
        existing.taxRateBp = 600;
        existing.buyerName = "B";
        existing.status = "APPLIED";
        return existing;
    }

    private static SettleOrderPO settleOrder(String period, long net) {
        SettleOrderPO po = new SettleOrderPO();
        po.tenantId = "T1";
        po.period = period;
        po.net = net;
        return po;
    }
}
