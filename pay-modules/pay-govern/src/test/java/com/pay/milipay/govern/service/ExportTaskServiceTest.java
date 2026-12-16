package com.pay.milipay.govern.service;

import com.pay.milipay.govern.*;
import com.pay.milipay.govern.service.*;
import com.pay.milipay.govern.repository.*;
import com.pay.milipay.govern.repository.model.*;

import com.pay.milipay.govern.service.impl.ExportTaskServiceImpl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.pay.milipay.govern.repository.model.ExportAuditPO;
import org.mockito.ArgumentCaptor;

import com.pay.milipay.common.error.BizException;
import com.pay.milipay.govern.repository.model.ExportTaskPO;
import com.pay.milipay.govern.repository.ExportTaskRepository;
import com.pay.milipay.govern.service.ExportTaskService;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** P2-14 B2 导出任务：真实写文件、失败不伪造 DONE、下载路径受限。 */
class ExportTaskServiceTest {

    @TempDir
    Path tempDir;

    private ExportTaskPO task(String status) {
        ExportTaskPO po = new ExportTaskPO();
        po.id = 1L;
        po.exportNo = "EX1";
        po.exportType = "TRADE";
        po.status = status;
        po.createdBy = "tester";
        return po;
    }

    @Test
    void runWritesCsvAndMarksDone() throws Exception {
        ExportTaskRepository mapper = mock(ExportTaskRepository.class);
        ExportTaskPO po = task("PENDING");
        when(mapper.selectOne(any())).thenReturn(po);
        ExportTaskService service = new ExportTaskServiceImpl(mapper, mock(com.pay.milipay.govern.repository.ExportAuditRepository.class), tempDir.toString());

        Map<String, Object> row = new LinkedHashMap<>();
        row.put("pay_no", "P1");
        row.put("mch_no", "M1,comma");
        service.run("EX1", () -> List.of(row));

        assertThat(po.status).isEqualTo("DONE");
        assertThat(po.rowCnt).isEqualTo(1);
        Path file = service.requireFile("EX1");
        String content = Files.readString(file);
        assertThat(content).contains("pay_no,mch_no").contains("\"M1,comma\"");
    }

    @Test
    void failureMarksFailedAndDownloadRejected() {
        ExportTaskRepository mapper = mock(ExportTaskRepository.class);
        ExportTaskPO po = task("PENDING");
        when(mapper.selectOne(any())).thenReturn(po);
        ExportAuditRepository audit = mock(ExportAuditRepository.class);
        ExportTaskService service = new ExportTaskServiceImpl(mapper, audit, tempDir.toString());

        service.run("EX1", () -> {
            throw new IllegalStateException("boom");
        });

        assertThat(po.status).isEqualTo("FAILED");
        assertThatThrownBy(() -> service.requireFile("EX1")).isInstanceOf(BizException.class);
        // B6A-P3-3：失败任务同样写 export_audit，row_cnt 为空并记录失败原因。
        ArgumentCaptor<ExportAuditPO> captor = ArgumentCaptor.forClass(ExportAuditPO.class);
        verify(audit).insert(captor.capture());
        assertThat(captor.getValue().rowCnt).isNull();
        assertThat(captor.getValue().failReason).isEqualTo("boom");
        assertThat(captor.getValue().exportNo).isEqualTo("EX1");
    }

    @Test
    void csvEscapesFormulaInjectionCells() throws Exception {
        ExportTaskRepository mapper = mock(ExportTaskRepository.class);
        ExportTaskPO po = task("PENDING");
        when(mapper.selectOne(any())).thenReturn(po);
        ExportAuditRepository audit = mock(ExportAuditRepository.class);
        ExportTaskService service = new ExportTaskServiceImpl(mapper, audit, tempDir.toString());

        Map<String, Object> row = new LinkedHashMap<>();
        row.put("mch_name", "=1+1");
        row.put("plus", "+SUM(A1)");
        row.put("at", "@cmd");
        row.put("dash_formula", "-1+2");
        row.put("dash_amount", "-12.50");
        row.put("plain", "normal");
        service.run("EX1", () -> List.of(row));

        String content = Files.readString(service.requireFile("EX1"));
        assertThat(content).contains("'=1+1");
        assertThat(content).contains("'+SUM(A1)");
        assertThat(content).contains("'@cmd");
        assertThat(content).contains("'-1+2");
        // 负数金额保持数值，避免退款负数被转成文本。
        assertThat(content).contains(",-12.50,");
        assertThat(content).doesNotContain("'-12.50");
        // 成功导出审计不写失败原因。
        ArgumentCaptor<ExportAuditPO> captor = ArgumentCaptor.forClass(ExportAuditPO.class);
        verify(audit).insert(captor.capture());
        assertThat(captor.getValue().rowCnt).isEqualTo(1);
        assertThat(captor.getValue().failReason).isNull();
    }

    @Test
    void pendingTaskCannotDownload() {
        ExportTaskRepository mapper = mock(ExportTaskRepository.class);
        when(mapper.selectOne(any())).thenReturn(task("PENDING"));
        ExportTaskService service = new ExportTaskServiceImpl(mapper, mock(com.pay.milipay.govern.repository.ExportAuditRepository.class), tempDir.toString());
        assertThatThrownBy(() -> service.requireFile("EX1")).isInstanceOf(BizException.class);
    }

    /** §15.6.4：导出审计必须记录租户范围、行数、用途与文件哈希（下载计数另由下载入口维护）。 */
    @Test
    void export_audit_records_tenant_scope_row_count_and_file_hash() {
        ExportTaskRepository mapper = mock(ExportTaskRepository.class);
        ExportTaskPO po = task("PENDING");
        po.tenantId = "T1";
        po.purpose = "审计排查";
        when(mapper.selectOne(any())).thenReturn(po);
        ExportAuditRepository audit = mock(ExportAuditRepository.class);
        ExportTaskService service = new ExportTaskServiceImpl(mapper, audit, tempDir.toString());

        service.run("EX1", () -> List.of(Map.of("trace_id", "tr1")));

        ArgumentCaptor<ExportAuditPO> captor = ArgumentCaptor.forClass(ExportAuditPO.class);
        verify(audit).insert(captor.capture());
        ExportAuditPO written = captor.getValue();
        assertThat(written.tenantId).isEqualTo("T1");
        assertThat(written.scope).contains("T1");
        assertThat(written.purpose).isEqualTo("审计排查");
        assertThat(written.rowCnt).isEqualTo(1);
        assertThat(written.fileHash).hasSize(64);
    }
}
