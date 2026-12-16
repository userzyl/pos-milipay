package com.pay.milipay.govern.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.pay.milipay.common.error.BizException;
import com.pay.milipay.govern.mapper.CallbackRecordQueryMapper;
import com.pay.milipay.govern.mapper.JobRecordQueryMapper;
import com.pay.milipay.govern.mapper.PayOrderTraceQueryMapper;
import com.pay.milipay.govern.mapper.RouteDecisionLogQueryMapper;
import com.pay.milipay.govern.repository.AccessLogRepository;
import com.pay.milipay.govern.repository.ActAsLogRepository;
import com.pay.milipay.govern.repository.ChannelApiLogRepository;
import com.pay.milipay.govern.repository.ExportAuditRepository;
import com.pay.milipay.govern.repository.LoginLogRepository;
import com.pay.milipay.govern.repository.OpLogRepository;
import com.pay.milipay.govern.repository.SecurityEventLogRepository;
import com.pay.milipay.govern.repository.ViewAsLogRepository;
import com.pay.milipay.govern.repository.model.ChannelApiLogPO;
import com.pay.milipay.govern.repository.model.OpLogPO;
import com.pay.milipay.govern.service.LogQueryService.Category;
import com.pay.milipay.govern.service.LogQueryService.LogEntry;
import com.pay.milipay.govern.service.LogQueryService.LogPage;
import com.pay.milipay.govern.service.LogQueryService.SearchCommand;
import com.pay.milipay.govern.service.LogQueryService.TraceView;
import com.pay.milipay.govern.service.impl.LogQueryServiceImpl;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.test.util.ReflectionTestUtils;

/** §15.6.1 / §15.6.2：资金类日志类别路由、租户隔离与 traceId 全链路聚合。 */
class FundLogCategoriesTest {

    private OpLogRepository opLogRepository;
    private ChannelApiLogRepository channelApiLogRepository;
    private CallbackRecordQueryMapper callbackMapper;
    private JobRecordQueryMapper jobMapper;
    private RouteDecisionLogQueryMapper routeMapper;
    private PayOrderTraceQueryMapper payTraceMapper;
    private LogQueryServiceImpl service;

    @BeforeEach
    void setUp() {
        opLogRepository = mock(OpLogRepository.class);
        channelApiLogRepository = mock(ChannelApiLogRepository.class);
        callbackMapper = mock(CallbackRecordQueryMapper.class);
        jobMapper = mock(JobRecordQueryMapper.class);
        routeMapper = mock(RouteDecisionLogQueryMapper.class);
        payTraceMapper = mock(PayOrderTraceQueryMapper.class);
        service = new LogQueryServiceImpl(opLogRepository, mock(LoginLogRepository.class),
                mock(AccessLogRepository.class), mock(ActAsLogRepository.class),
                mock(ViewAsLogRepository.class), mock(ExportAuditRepository.class),
                channelApiLogRepository, mock(SecurityEventLogRepository.class));
        ReflectionTestUtils.setField(service, "callbackRecordQueryMapper", callbackMapper);
        ReflectionTestUtils.setField(service, "jobRecordQueryMapper", jobMapper);
        ReflectionTestUtils.setField(service, "routeDecisionLogQueryMapper", routeMapper);
        ReflectionTestUtils.setField(service, "payOrderTraceQueryMapper", payTraceMapper);
    }

    private SearchCommand command(Category category) {
        return new SearchCommand(category, "T1", null, null, null, null, null,
                LocalDateTime.now().minusDays(1), LocalDateTime.now(), 1, 20);
    }

    private static ChannelApiLogPO channelRow() {
        ChannelApiLogPO po = new ChannelApiLogPO();
        po.id = 1L;
        po.tenantId = "T1";
        po.channelCode = "WXPAY";
        po.direction = "OUTBOUND";
        po.api = "QUERY";
        po.success = 1;
        po.bizNo = "P1";
        po.refNo = "P1";
        po.amount = 1000L;
        po.costMs = 23;
        po.triggerType = "JOB";
        po.channelStatus = "SUCCESS";
        po.snapshotJson = "{\"amountFen\":1000}";
        po.createdAt = LocalDateTime.now();
        return po;
    }

    @Test
    void channel_interaction_and_query_trace_route_to_channel_api_log() {
        when(channelApiLogRepository.searchScopedCount(any(), any(), any(), any(), any(), any(),
                any(), any(), any())).thenReturn(1L);
        when(channelApiLogRepository.searchScoped(any(), any(), any(), any(), any(), any(), any(),
                any(), any(), anyInt(), anyInt())).thenReturn(List.of(channelRow()));

        LogPage page = service.search(command(Category.CHANNEL_INTERACTION));
        assertThat(page.total()).isEqualTo(1L);
        LogEntry entry = page.list().get(0);
        assertThat(entry.channelCode()).isEqualTo("WXPAY");
        assertThat(entry.amount()).isEqualTo(1000L);
        assertThat(entry.costMs()).isEqualTo(23);

        LogPage query = service.search(command(Category.QUERY_TRACE));
        assertThat(query.total()).isEqualTo(1L);
        // QUERY_TRACE 只取查单接口族，必须把 apiFamily=QUERY 传给仓储
        Mockito.verify(channelApiLogRepository).searchScopedCount(eq("T1"), any(), any(),
                eq("QUERY"), any(), any(), any(), any(), any());
    }

    @Test
    void callback_and_job_categories_route_to_their_tables() {
        Map<String, Object> callback = new LinkedHashMap<>();
        callback.put("id", 2L);
        callback.put("tenantId", "T1");
        callback.put("channelCode", "WXPAY");
        callback.put("outTradeNo", "P1");
        callback.put("amount", 1000L);
        callback.put("costMs", 8);
        callback.put("processResult", "SUCCESS");
        callback.put("verifyResult", "PASS");
        callback.put("receivedAt", LocalDateTime.now());
        when(callbackMapper.searchCount(any(), any(), any(), any(), any(), any(), any()))
                .thenReturn(1L);
        when(callbackMapper.search(any(), any(), any(), any(), any(), any(), any(), anyInt(),
                anyInt())).thenReturn(List.of(callback));

        LogPage cb = service.search(command(Category.CALLBACK));
        assertThat(cb.list().get(0).module()).isEqualTo("CALLBACK");
        assertThat(cb.list().get(0).result()).isEqualTo("SUCCESS");
        assertThat(cb.list().get(0).verifyResult()).isEqualTo("PASS");
        assertThat(cb.list().get(0).amount()).isEqualTo(1000L);

        Map<String, Object> job = new LinkedHashMap<>();
        job.put("id", 3L);
        job.put("tenantId", "T1");
        job.put("jobNo", "J1");
        job.put("jobCode", "T-01");
        job.put("status", "SUCCESS");
        job.put("triggerType", "SCHEDULED");
        job.put("plannedAt", LocalDateTime.now());
        when(jobMapper.searchCount(any(), any(), any(), any(), any(), any(), any())).thenReturn(1L);
        when(jobMapper.search(any(), any(), any(), any(), any(), any(), any(), anyInt(),
                anyInt())).thenReturn(List.of(job));

        LogPage jobPage = service.search(command(Category.JOB));
        assertThat(jobPage.list().get(0).module()).isEqualTo("JOB");
        assertThat(jobPage.list().get(0).action()).isEqualTo("T-01");
        assertThat(jobPage.list().get(0).triggerType()).isEqualTo("SCHEDULED");
    }

    @Test
    void fund_op_only_queries_fund_modules() {
        OpLogPO po = new OpLogPO();
        po.id = 9L;
        po.tenantId = "T1";
        po.operator = "U1";
        po.module = "SETTLE";
        po.action = "SETTLE_CREATE";
        po.targetRef = "SO1";
        po.createdAt = LocalDateTime.now();
        when(opLogRepository.searchFundCount(any(), any(), any(), any(), any(), any(), any()))
                .thenReturn(1L);
        when(opLogRepository.searchFund(any(), any(), any(), any(), any(), any(), any(), anyInt(),
                anyInt())).thenReturn(List.of(po));

        LogPage page = service.search(command(Category.FUND_OP));

        assertThat(page.list().get(0).module()).isEqualTo("SETTLE");
        assertThat(page.list().get(0).targetRef()).isEqualTo("SO1");
        Mockito.verify(opLogRepository).searchFundCount(eq("T1"), any(), any(), any(), any(),
                any(), any());
    }

    @Test
    void tenant_admin_detail_rejects_cross_tenant_row() {
        OpLogPO po = new OpLogPO();
        po.id = 7L;
        po.tenantId = "T1";
        po.module = "SETTLE";
        po.action = "SETTLE_CREATE";
        po.createdAt = LocalDateTime.now();
        when(opLogRepository.findByIdScoped(7L, "T2")).thenReturn(po);
        when(opLogRepository.findByIdScoped(7L, "T1")).thenReturn(po);

        assertThatThrownBy(() -> service.detail(Category.OP, 7L, "T2", false))
                .isInstanceOf(BizException.class);
        assertThat(service.detail(Category.OP, 7L, "T1", false).tenantId()).isEqualTo("T1");
    }

    @Test
    void trace_aggregates_order_route_channel_callback_and_persist_nodes() {
        LocalDateTime base = LocalDateTime.now().minusSeconds(4);
        OpLogPO op = new OpLogPO();
        op.module = "TRADE";
        op.action = "CREATE";
        op.targetRef = "P1";
        op.tenantId = "T1";
        op.createdAt = base;
        when(opLogRepository.byTraceId("tr1")).thenReturn(List.of(op));

        ChannelApiLogPO channel = channelRow();
        channel.createdAt = base.plusSeconds(2);
        when(channelApiLogRepository.byTraceId("tr1", "T1")).thenReturn(List.of(channel));

        Map<String, Object> callback = new LinkedHashMap<>();
        callback.put("outTradeNo", "P1");
        callback.put("processResult", "SUCCESS");
        callback.put("receivedAt", base.plusSeconds(3));
        when(callbackMapper.byTraceId("tr1", "T1")).thenReturn(List.of(callback));

        Map<String, Object> route = new LinkedHashMap<>();
        route.put("payNo", "P1");
        route.put("finalSourceNo", "S1");
        route.put("decidedAt", base.plusSeconds(1));
        when(routeMapper.byTraceId("tr1", "T1")).thenReturn(List.of(route));

        Map<String, Object> trace = new LinkedHashMap<>();
        trace.put("payNo", "P1");
        trace.put("toStatus", "SUCCESS");
        trace.put("source", "CHANNEL");
        trace.put("occurredAt", base.plusSeconds(4));
        when(payTraceMapper.byTraceId("tr1", "T1")).thenReturn(List.of(trace));

        TraceView view = service.trace("tr1", "T1");

        assertThat(view.nodes()).extracting(LogQueryService.TraceNode::module)
                .containsExactly("TRADE", "ROUTE", "CHANNEL", "CALLBACK", "TRADE");
        assertThat(view.nodes().get(2).result()).isEqualTo("SUCCESS");
        assertThat(view.nodes().get(2).elapsedMs()).isEqualTo(1000L);
    }
}
