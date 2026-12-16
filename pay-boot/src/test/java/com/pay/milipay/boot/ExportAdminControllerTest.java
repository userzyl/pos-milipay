package com.pay.milipay.boot;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.pay.milipay.boot.security.PermissionInterceptor;
import com.pay.milipay.boot.web.GlobalExceptionHandler;
import com.pay.milipay.contracts.govern.ExportDataApi;
import com.pay.milipay.contracts.identity.PermissionCodes;
import com.pay.milipay.govern.controller.admin.ExportAdminController;
import com.pay.milipay.govern.repository.model.ExportTaskPO;
import com.pay.milipay.govern.service.ExportTaskService;
import com.pay.milipay.isolation.context.DataScope;
import com.pay.milipay.isolation.security.SecurityContext;
import com.pay.milipay.isolation.security.TokenClaims;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.ArgumentCaptor;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

/** B6A-P2-3：5 个 B1 导出端点 + 任务查询/下载的成功与权限路径。 */
class ExportAdminControllerTest {

    @TempDir
    Path tempDir;

    private ExportTaskService exportService;
    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        exportService = mock(ExportTaskService.class);
        ExportTaskPO po = new ExportTaskPO();
        po.id = 1L;
        po.exportNo = "EX1";
        po.exportType = "CHANNELS";
        po.status = "PENDING";
        po.createdBy = "U1";
        when(exportService.submit(any())).thenReturn(po);
        when(exportService.find("EX1")).thenReturn(po);
        mvc = MockMvcBuilders.standaloneSetup(
                        new ExportAdminController(exportService, List.<ExportDataApi>of()))
                .addInterceptors(new PermissionInterceptor(new ObjectMapper(), null))
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    @AfterEach
    void clear() {
        SecurityContext.clear();
    }

    private void platformAdmin() {
        SecurityContext.set(new TokenClaims("U1", "0", "0", List.of("ADMIN"),
                List.of(PermissionCodes.TRADE_ORDER_EXPORT, PermissionCodes.FINANCE_SETTLEMENT_EXPORT,
                        PermissionCodes.SAAS_TENANT_EXPORT, PermissionCodes.SAAS_BILL_EXPORT,
                        PermissionCodes.SAAS_RENEWAL_EXPORT, PermissionCodes.CHANNEL_CHANNEL_EXPORT,
                        PermissionCodes.CHANNEL_SOURCE_EXPORT, PermissionCodes.SP_PROFILE_EXPORT,
                        PermissionCodes.MERCHANT_PROFILE_EXPORT, PermissionCodes.MERCHANT_DIRECT_EXPORT,
                        PermissionCodes.EXPORT_TASK_READ, PermissionCodes.EXPORT_TASK_DOWNLOAD),
                DataScope.PLATFORM, "MGMT", "DIRECT", 0L, Long.MAX_VALUE, 1, "S1", false, false));
    }

    @Test
    void fiveB1ExportEndpointsSubmitTasks() throws Exception {
        platformAdmin();

        mvc.perform(post("/v1/admin/channel/export")).andExpect(status().isOk());
        mvc.perform(post("/v1/admin/source/export")).andExpect(status().isOk());
        mvc.perform(post("/v1/admin/sp/export")).andExpect(status().isOk());
        mvc.perform(post("/v1/admin/mch/export")).andExpect(status().isOk());
        mvc.perform(post("/v1/admin/dm/export")).andExpect(status().isOk());

        ArgumentCaptor<ExportTaskService.ExportSubmission> captor =
                ArgumentCaptor.forClass(ExportTaskService.ExportSubmission.class);
        verify(exportService, org.mockito.Mockito.times(5)).submit(captor.capture());
        assertThat(captor.getAllValues()).extracting(ExportTaskService.ExportSubmission::exportType)
                .containsExactly(ExportDataApi.CHANNELS, ExportDataApi.SOURCES,
                        ExportDataApi.SERVICE_PROVIDERS, ExportDataApi.MERCHANTS,
                        ExportDataApi.DIRECT_MERCHANTS);
        assertThat(captor.getAllValues()).allMatch(s -> "U1".equals(s.operator()));
    }

    @Test
    void exportIsRejectedOutsidePlatformScope() throws Exception {
        SecurityContext.set(new TokenClaims("U2", "T1", null, List.of("MCH_ADMIN"),
                List.of(PermissionCodes.CHANNEL_CHANNEL_EXPORT), DataScope.MERCHANT,
                "MCH", "INDIRECT", 0L, Long.MAX_VALUE, 1, "S2", false, false));

        mvc.perform(post("/v1/admin/channel/export")).andExpect(status().isForbidden());
    }

    @Test
    void exportWithoutPermissionCodeIsForbidden() throws Exception {
        SecurityContext.set(new TokenClaims("U3", "0", "0", List.of("ADMIN"), List.of(),
                DataScope.PLATFORM, "MGMT", "DIRECT", 0L, Long.MAX_VALUE, 1, "S3", false, false));

        mvc.perform(post("/v1/admin/source/export")).andExpect(status().isForbidden());
    }

    @Test
    void taskAndDownloadSucceed() throws Exception {
        platformAdmin();
        Path file = Files.writeString(tempDir.resolve("EX1.csv"), "a,b\n");
        when(exportService.requireFile("EX1")).thenReturn(file);
        when(exportService.fileName("EX1")).thenReturn("EX1.csv");

        mvc.perform(get("/v1/admin/export/EX1")).andExpect(status().isOk());
        mvc.perform(get("/v1/admin/export/EX1/download"))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Disposition",
                        org.hamcrest.Matchers.containsString("EX1.csv")));
    }
}
