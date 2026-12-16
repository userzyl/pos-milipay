package com.pay.milipay.govern.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.pay.milipay.common.error.BizException;
import com.pay.milipay.common.trace.TraceContext;
import com.pay.milipay.contracts.govern.ExportAuditApi;
import com.pay.milipay.govern.repository.ExportAuditRepository;
import com.pay.milipay.govern.repository.ExportTaskRepository;
import com.pay.milipay.govern.repository.model.ExportAuditPO;
import com.pay.milipay.govern.repository.model.ExportTaskPO;
import com.pay.milipay.govern.service.impl.ExportAuditApiImpl;
import com.pay.milipay.govern.service.impl.ExportTaskServiceImpl;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.ArgumentCaptor;

/** B6c-R2：导出提交治理字段回填（P3-3）、水印租户+操作人（P3-2）、租户同形 404、审计端口映射。 */
class ExportTaskServiceSubmitTest {

    @TempDir
    Path tempDir;

    @AfterEach
    void clearTrace() {
        TraceContext.clear();
    }

    @Test
    void submitBackfillsVersionTimestampsAndRequestTraceId() {
        ExportTaskRepository mapper = mock(ExportTaskRepository.class);
        AtomicReference<ExportTaskPO> stored = new AtomicReference<>();
        when(mapper.insert(any())).thenAnswer(invocation -> {
            stored.set(invocation.getArgument(0));
            return 1;
        });
        ExportTaskService service = new ExportTaskServiceImpl(mapper,
                mock(ExportAuditRepository.class), tempDir.toString());
        TraceContext.begin("tr_submit", "req_submit");

        ExportTaskPO po = service.submit(new ExportTaskService.ExportSubmission(
                "TRADE", "t1", "{}", "U9", List::of));

        assertThat(po.version).isZero();
        assertThat(po.createdAt).isNotNull();
        assertThat(po.updatedAt).isNotNull();
        assertThat(po.traceId).isEqualTo("tr_submit");
        assertThat(stored.get()).isSameAs(po);
        assertThat(po.status).isEqualTo("PENDING");
        assertThat(po.createdBy).isEqualTo("U9");
    }

    @Test
    void submitGeneratesTraceIdWhenRequestContextMissing() {
        ExportTaskRepository mapper = mock(ExportTaskRepository.class);
        when(mapper.insert(any())).thenReturn(1);
        ExportTaskService service = new ExportTaskServiceImpl(mapper,
                mock(ExportAuditRepository.class), tempDir.toString());

        ExportTaskPO po = service.submit(new ExportTaskService.ExportSubmission(
                "TRADE", "t1", "{}", "U9", List::of));

        assertThat(po.traceId).isNotBlank();
        assertThat(po.traceId).startsWith("tr_");
    }

    @Test
    void csvWatermarkCarriesTenantAndOperatorAndAuditScopeMatches() throws Exception {
        ExportTaskRepository mapper = mock(ExportTaskRepository.class);
        ExportTaskPO po = new ExportTaskPO();
        po.exportNo = "EXW1";
        po.tenantId = "TMCH9";
        po.exportType = "TRADE";
        po.status = "PENDING";
        po.createdBy = "U9";
        when(mapper.selectOne(any())).thenReturn(po);
        ExportAuditRepository audit = mock(ExportAuditRepository.class);
        ExportTaskService service = new ExportTaskServiceImpl(mapper, audit, tempDir.toString());

        Map<String, Object> row = new LinkedHashMap<>();
        row.put("pay_no", "P1");
        service.run("EXW1", () -> List.of(row));

        String content = Files.readString(service.requireFile("EXW1"));
        assertThat(content).startsWith(
                "\uFEFF# POS-MiliPay export type=TRADE tenant=TMCH9 operator=U9 ");
        assertThat(content).contains("\npay_no\nP1\n");
        ArgumentCaptor<ExportAuditPO> captor = ArgumentCaptor.forClass(ExportAuditPO.class);
        verify(audit).insert(captor.capture());
        assertThat(captor.getValue().scope).isEqualTo("TRADE:TMCH9");
        assertThat(captor.getValue().operator).isEqualTo("U9");
        assertThat(captor.getValue().rowCnt).isEqualTo(1);
    }

    @Test
    void findForTenantRejectsForeignOrMissingTenantWithSameShape() {
        ExportTaskRepository mapper = mock(ExportTaskRepository.class);
        ExportTaskPO foreign = new ExportTaskPO();
        foreign.exportNo = "EX1";
        foreign.tenantId = "t2";
        foreign.status = "DONE";
        foreign.fileRef = "EX1.csv";
        when(mapper.selectOne(any())).thenReturn(foreign);
        ExportTaskService service = new ExportTaskServiceImpl(mapper,
                mock(ExportAuditRepository.class), tempDir.toString());

        // 跨租户与租户空都走同一 RESOURCE_NOT_FOUND（70300002），不暴露任务存在性。
        assertThatThrownBy(() -> service.findForTenant("EX1", "t1"))
                .isInstanceOfSatisfying(BizException.class,
                        e -> assertThat(e.errorCode().code()).isEqualTo("70300002"));
        assertThatThrownBy(() -> service.findForTenant("EX1", null))
                .isInstanceOfSatisfying(BizException.class,
                        e -> assertThat(e.errorCode().code()).isEqualTo("70300002"));
        assertThatThrownBy(() -> service.requireFileForTenant("EX1", "t1"))
                .isInstanceOfSatisfying(BizException.class,
                        e -> assertThat(e.errorCode().code()).isEqualTo("70300002"));
        // 本租户正常返回。
        assertThat(service.findForTenant("EX1", "t2").exportNo).isEqualTo("EX1");
    }

    @Test
    void exportAuditApiMapsEntryWithScopeDefaultsAndTruncation() {
        ExportAuditRepository audit = mock(ExportAuditRepository.class);
        ExportAuditApi api = new ExportAuditApiImpl(audit);

        api.record(new ExportAuditApi.Entry("ST9", "SETTLE", "t1", "U9", "10.0.0.8", 1, null));
        ArgumentCaptor<ExportAuditPO> captor = ArgumentCaptor.forClass(ExportAuditPO.class);
        verify(audit).insert(captor.capture());
        ExportAuditPO po = captor.getValue();
        assertThat(po.auditNo).startsWith("EA");
        assertThat(po.exportNo).isEqualTo("ST9");
        assertThat(po.operator).isEqualTo("U9");
        assertThat(po.clientIp).isEqualTo("10.0.0.8");
        assertThat(po.scope).isEqualTo("SETTLE:t1");
        assertThat(po.rowCnt).isEqualTo(1);
        assertThat(po.failReason).isNull();
        assertThat(po.createdAt).isNotNull();

        String longReason = "x".repeat(200);
        api.record(new ExportAuditApi.Entry("ST10", "SETTLE", null, " ", null, null, longReason));
        verify(audit, org.mockito.Mockito.times(2)).insert(captor.capture());
        ExportAuditPO fallback = captor.getValue();
        assertThat(fallback.operator).isEqualTo("SYSTEM");
        assertThat(fallback.scope).isEqualTo("SETTLE:ALL");
        assertThat(fallback.rowCnt).isNull();
        assertThat(fallback.failReason).hasSize(128);
    }
}
