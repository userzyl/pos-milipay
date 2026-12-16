package com.pay.milipay.boot;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.pay.milipay.boot.security.PermissionInterceptor;
import com.pay.milipay.boot.web.GlobalExceptionHandler;
import com.pay.milipay.common.error.BizException;
import com.pay.milipay.common.error.CommonErrorCode;
import com.pay.milipay.contracts.govern.ExportAuditApi;
import com.pay.milipay.contracts.govern.ExportDataApi;
import com.pay.milipay.contracts.merchant.MerchantQueryApi;
import com.pay.milipay.govern.controller.dto.ExportTaskVo;
import com.pay.milipay.govern.controller.merchant.MerchantExportController;
import com.pay.milipay.govern.repository.model.ExportTaskPO;
import com.pay.milipay.govern.service.ExportTaskService;
import com.pay.milipay.isolation.context.DataScope;
import com.pay.milipay.isolation.security.SecurityContext;
import com.pay.milipay.isolation.security.TokenClaims;
import com.pay.milipay.settle.controller.merchant.MerchantFinanceController;
import com.pay.milipay.settle.repository.model.SettleOrderPO;
import com.pay.milipay.settle.service.InvoiceService;
import com.pay.milipay.settle.service.SettleQueryService;
import com.pay.milipay.settle.service.SettleService;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.ArgumentCaptor;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

/**
 * B6c-R2：MCH 交易导出/任务轮询/任务下载、结算单下载 4 端点。
 * 覆盖成功、逐码缺失 403、平台令牌 403、跨租户/不存在 404 同形、失败任务 409、
 * 结算 CSV 的 水印/字段/公式注入 与导出审计。
 */
class MerchantB6cEndpointsTest {

    private static final List<String> ALL_CODES = List.of(
            "mch.trade.export", "mch.export.task.read", "mch.export.task.download",
            "mch.settlement.download");

    @TempDir
    Path tempDir;

    private ExportTaskService exportService;
    private SettleService settleService;
    private ExportDataApi tradeDataApi;
    private ExportAuditApi auditApi;
    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        exportService = mock(ExportTaskService.class);
        settleService = mock(SettleService.class);
        tradeDataApi = mock(ExportDataApi.class);
        auditApi = mock(ExportAuditApi.class);
        when(tradeDataApi.supports(ExportDataApi.TRADE)).thenReturn(true);
        // B-21 接线后控制器会先探测行数：这里让探测返回超阈值条数，
        // 使该用例保持在"异步提交"分支（原断言 verify(submit) 的语义不变）。
        when(tradeDataApi.rows(any(), any(), anyInt())).thenAnswer(inv -> {
            int limit = inv.getArgument(2);
            java.util.List<Map<String, Object>> rows = new java.util.ArrayList<>();
            int count = Math.min(limit, 5001);
            for (int i = 0; i < count; i++) {
                rows.add(Map.of("i", i));
            }
            return rows;
        });
        mvc = MockMvcBuilders.standaloneSetup(
                        new MerchantExportController(exportService, List.of(tradeDataApi)),
                        new MerchantFinanceController(mock(SettleQueryService.class), settleService,
                                mock(InvoiceService.class), mock(MerchantQueryApi.class),
                                List.of(auditApi)))
                .addInterceptors(new PermissionInterceptor(new ObjectMapper(), null))
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    @AfterEach
    void clear() {
        SecurityContext.clear();
    }

    @Test
    void allFourEndpointsSucceedWithGovernanceFieldsAndAudit() throws Exception {
        SecurityContext.set(merchantClaims(ALL_CODES));
        ExportTaskPO submitted = task("EX1", "t1", "PENDING");
        when(exportService.submit(any())).thenReturn(submitted);
        when(exportService.findForTenant("EX1", "t1")).thenReturn(task("EX1", "t1", "DONE"));
        Path file = tempDir.resolve("EX1.csv");
        Files.writeString(file, "\uFEFF# watermark\nexport\n");
        when(exportService.requireFileForTenant("EX1", "t1")).thenReturn(file);
        when(exportService.fileName("EX1")).thenReturn("EX1.csv");
        when(settleService.require("t1", "ST9")).thenReturn(settle("ST9", "t1", "CALCULATED", 990L));

        mvc.perform(post("/v1/mch/trades/export").param("status", "SUCCESS").param("pay_no", "P1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.exportNo").value("EX1"))
                .andExpect(jsonPath("$.data.tenantId").value("t1"))
                .andExpect(jsonPath("$.data.status").value("PENDING"))
                .andExpect(jsonPath("$.data.version").value(0))
                .andExpect(jsonPath("$.data.createdAt").isNotEmpty())
                .andExpect(jsonPath("$.data.updatedAt").isNotEmpty())
                .andExpect(jsonPath("$.data.traceId").isNotEmpty());
        // 提交过滤器固定当前租户，客户端无法越权导出他家。
        ArgumentCaptor<ExportTaskService.ExportSubmission> submission =
                ArgumentCaptor.forClass(ExportTaskService.ExportSubmission.class);
        verify(exportService).submit(submission.capture());
        org.assertj.core.api.Assertions.assertThat(submission.getValue().tenantId()).isEqualTo("t1");
        org.assertj.core.api.Assertions.assertThat(submission.getValue().filterJson())
                .contains("\"tenantId\":\"t1\"");

        mvc.perform(get("/v1/mch/export/EX1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("DONE"));
        mvc.perform(get("/v1/mch/export/EX1/download")).andExpect(status().isOk());

        MvcResult download = mvc.perform(get("/v1/mch/settlements/ST9/download"))
                .andExpect(status().isOk())
                .andReturn();
        String csv = new String(download.getResponse().getContentAsByteArray(),
                StandardCharsets.UTF_8);
        org.assertj.core.api.Assertions.assertThat(csv)
                .startsWith("\uFEFF# POS-MiliPay export type=SETTLE tenant=t1 operator=U1 ")
                .contains("\nsettle_no,tenant_id,period,cycle,gross,fee,refund_amt,adjust_amt,net,status\n")
                .contains("ST9,t1,202612,D0,1000,10,0,0,990,CALCULATED");
        ArgumentCaptor<ExportAuditApi.Entry> entry = ArgumentCaptor.forClass(ExportAuditApi.Entry.class);
        verify(auditApi).record(entry.capture());
        org.assertj.core.api.Assertions.assertThat(entry.getValue().exportNo()).isEqualTo("ST9");
        org.assertj.core.api.Assertions.assertThat(entry.getValue().exportType()).isEqualTo("SETTLE");
        org.assertj.core.api.Assertions.assertThat(entry.getValue().tenantId()).isEqualTo("t1");
        org.assertj.core.api.Assertions.assertThat(entry.getValue().operator()).isEqualTo("U1");
        org.assertj.core.api.Assertions.assertThat(entry.getValue().rowCnt()).isEqualTo(1);
        org.assertj.core.api.Assertions.assertThat(entry.getValue().failReason()).isNull();
    }

    @Test
    void everyEndpointReturns403WhenItsOwnCodeIsMissing() throws Exception {
        stubsForSuccess();
        List<MockHttpServletRequestBuilder> requests = List.of(
                post("/v1/mch/trades/export"),
                get("/v1/mch/export/EX1"),
                get("/v1/mch/export/EX1/download"),
                get("/v1/mch/settlements/ST9/download"));
        for (int i = 0; i < requests.size(); i++) {
            String missing = ALL_CODES.get(i);
            List<String> granted = ALL_CODES.stream().filter(code -> !code.equals(missing)).toList();
            SecurityContext.set(merchantClaims(granted));
            mvc.perform(requests.get(i))
                    .andExpect(status().isForbidden())
                    .andExpect(jsonPath("$.code").value("70300001"));
        }
    }

    @Test
    void platformScopeTokenIsRejectedOnAllFour() throws Exception {
        stubsForSuccess();
        SecurityContext.set(platformClaims(ALL_CODES));
        List<MockHttpServletRequestBuilder> requests = List.of(
                post("/v1/mch/trades/export"),
                get("/v1/mch/export/EX1"),
                get("/v1/mch/export/EX1/download"),
                get("/v1/mch/settlements/ST9/download"));
        for (MockHttpServletRequestBuilder request : requests) {
            mvc.perform(request)
                    .andExpect(status().isForbidden())
                    .andExpect(jsonPath("$.code").value("70300001"))
                    .andExpect(jsonPath("$.message").value("无该功能权限"));
        }
    }

    @Test
    void crossTenantAndNonexistentExportAre404SameShape() throws Exception {
        SecurityContext.set(merchantClaims(ALL_CODES));
        BizException notFound = new BizException(CommonErrorCode.RESOURCE_NOT_FOUND);
        when(exportService.findForTenant(eq("EX1"), eq("t1"))).thenThrow(notFound);
        when(exportService.findForTenant(eq("EX404"), eq("t1"))).thenThrow(
                new BizException(CommonErrorCode.RESOURCE_NOT_FOUND));
        when(exportService.requireFileForTenant(eq("EX1"), eq("t1"))).thenThrow(notFound);
        when(settleService.require(eq("t1"), eq("ST9"))).thenThrow(notFound);

        // 跨租户（任务存在但不属于 t1）与不存在走同一异常/同一响应形状，避免枚举资源。
        MvcResult crossTenant = mvc.perform(get("/v1/mch/export/EX1"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("70300002"))
                .andReturn();
        MvcResult nonexistent = mvc.perform(get("/v1/mch/export/EX404"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("70300002"))
                .andReturn();
        String crossBody = body(crossTenant);
        String missingBody = body(nonexistent);
        // 同形返回：错误码/消息一致；仅请求级 requestId/traceId 不同（每次随机生成）。
        ObjectMapper json = new ObjectMapper();
        com.fasterxml.jackson.databind.JsonNode crossJson = json.readTree(crossBody);
        com.fasterxml.jackson.databind.JsonNode missingJson = json.readTree(missingBody);
        ((com.fasterxml.jackson.databind.node.ObjectNode) crossJson).remove("requestId");
        ((com.fasterxml.jackson.databind.node.ObjectNode) crossJson).remove("traceId");
        ((com.fasterxml.jackson.databind.node.ObjectNode) missingJson).remove("requestId");
        ((com.fasterxml.jackson.databind.node.ObjectNode) missingJson).remove("traceId");
        org.assertj.core.api.Assertions.assertThat(crossJson).isEqualTo(missingJson);
        mvc.perform(get("/v1/mch/export/EX1/download")).andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("70300002"));
        mvc.perform(get("/v1/mch/settlements/ST9/download")).andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("70300002"));
    }

    @Test
    void failedTaskDownloadReturns409() throws Exception {
        SecurityContext.set(merchantClaims(ALL_CODES));
        when(exportService.requireFileForTenant("EX1", "t1")).thenThrow(new BizException(
                CommonErrorCode.ILLEGAL_STATE_TRANSITION, "导出任务尚未完成"));
        mvc.perform(get("/v1/mch/export/EX1/download"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("10500002"));
    }

    @Test
    void settleCsvEscapesFormulaInjectionAndKeepsNegativeAmounts() throws Exception {
        SecurityContext.set(merchantClaims(List.of("mch.settlement.download")));
        when(settleService.require("t1", "=cmd|1"))
                .thenReturn(settle("=cmd|1", "t1", "@status", -1250L));

        MvcResult result = mvc.perform(get("/v1/mch/settlements/{settleNo}/download", "=cmd|1"))
                .andExpect(status().isOk())
                .andReturn();
        String csv = new String(result.getResponse().getContentAsByteArray(),
                StandardCharsets.UTF_8);
        org.assertj.core.api.Assertions.assertThat(csv)
                .contains("'=cmd|1,t1,202612,D0,1000,10,0,0,-1250,'@status")
                .doesNotContain(",,'-1250");
    }

    private void stubsForSuccess() {
        when(exportService.submit(any())).thenReturn(task("EX1", "t1", "PENDING"));
        when(exportService.findForTenant("EX1", "t1")).thenReturn(task("EX1", "t1", "DONE"));
        when(settleService.require("t1", "ST9")).thenReturn(settle("ST9", "t1", "CALCULATED", 990L));
    }

    private static String body(MvcResult result) throws Exception {
        return result.getResponse().getContentAsString(StandardCharsets.UTF_8);
    }

    private static ExportTaskPO task(String exportNo, String tenantId, String status) {
        ExportTaskPO po = new ExportTaskPO();
        po.exportNo = exportNo;
        po.tenantId = tenantId;
        po.exportType = "TRADE";
        po.status = status;
        po.version = 0;
        po.createdAt = LocalDateTime.of(2026, 12, 6, 12, 0);
        po.updatedAt = po.createdAt;
        po.traceId = "tr_test";
        po.createdBy = "U1";
        return po;
    }

    private static SettleOrderPO settle(String settleNo, String tenantId, String status, Long net) {
        SettleOrderPO po = new SettleOrderPO();
        po.settleNo = settleNo;
        po.tenantId = tenantId;
        po.period = "202612";
        po.cycle = "D0";
        po.gross = 1000L;
        po.fee = 10L;
        po.refundAmt = 0L;
        po.adjustAmt = 0L;
        po.net = net;
        po.status = status;
        return po;
    }

    private static TokenClaims merchantClaims(List<String> permissions) {
        return new TokenClaims("U1", "t1", "SP1", List.of("MCH_ADMIN"), permissions,
                DataScope.MERCHANT, "MCH", "normal", 0L, Long.MAX_VALUE, 1,
                "S1", false, false);
    }

    private static TokenClaims platformClaims(List<String> permissions) {
        return new TokenClaims("U0", "0", null, List.of("ADMIN"), permissions,
                DataScope.PLATFORM, "ADMIN", "normal", 0L, Long.MAX_VALUE, 1,
                "S0", false, false);
    }
}
