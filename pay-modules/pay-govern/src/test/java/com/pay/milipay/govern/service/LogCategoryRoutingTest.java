package com.pay.milipay.govern.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.pay.milipay.common.error.BizException;
import com.pay.milipay.govern.repository.AccessLogRepository;
import com.pay.milipay.govern.repository.ActAsLogRepository;
import com.pay.milipay.govern.repository.ChannelApiLogRepository;
import com.pay.milipay.govern.repository.ExportAuditRepository;
import com.pay.milipay.govern.repository.LoginLogRepository;
import com.pay.milipay.govern.repository.OpLogRepository;
import com.pay.milipay.govern.repository.SecurityEventLogRepository;
import com.pay.milipay.govern.repository.ViewAsLogRepository;
import com.pay.milipay.govern.repository.model.AccessLogPO;
import com.pay.milipay.govern.repository.model.ActAsLogPO;
import com.pay.milipay.govern.repository.model.ChannelApiLogPO;
import com.pay.milipay.govern.repository.model.LoginLogPO;
import com.pay.milipay.govern.repository.model.SecurityEventLogPO;
import com.pay.milipay.govern.repository.model.ViewAsLogPO;
import com.pay.milipay.govern.service.LogQueryService.Category;
import com.pay.milipay.govern.service.LogQueryService.LogEntry;
import com.pay.milipay.govern.service.LogQueryService.LogPage;
import com.pay.milipay.govern.service.LogQueryService.SearchCommand;
import com.pay.milipay.govern.service.impl.LogQueryServiceImpl;
import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

/** S09 / §15.6：非操作日志类别按 category 路由到对应表；无平台库表的类别返回空页+附注。 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class LogCategoryRoutingTest {

    @Mock private OpLogRepository opLogRepository;
    @Mock private LoginLogRepository loginLogRepository;
    @Mock private AccessLogRepository accessLogRepository;
    @Mock private ActAsLogRepository actAsLogRepository;
    @Mock private ViewAsLogRepository viewAsLogRepository;
    @Mock private ExportAuditRepository exportAuditRepository;
    @Mock private ChannelApiLogRepository channelApiLogRepository;
    @Mock private SecurityEventLogRepository securityEventLogRepository;

    private LogQueryService service() {
        return new LogQueryServiceImpl(opLogRepository, loginLogRepository, accessLogRepository,
                actAsLogRepository, viewAsLogRepository, exportAuditRepository,
                channelApiLogRepository, securityEventLogRepository);
    }

    private SearchCommand command(Category category) {
        return new SearchCommand(category, "T1", null, null, null, null, null,
                LocalDateTime.now().minusDays(1), LocalDateTime.now(), 1, 20);
    }

    private static LoginLogPO loginRow() {
        LoginLogPO po = new LoginLogPO();
        po.id = 11L;
        po.userId = "U1";
        po.tenantId = "T1";
        po.entry = "OP";
        po.loginType = "PWD";
        po.result = "FAIL";
        po.failReason = "BAD_PWD";
        po.ip = "1.2.3.4";
        po.createdAt = LocalDateTime.now();
        return po;
    }

    private static AccessLogPO accessRow() {
        AccessLogPO po = new AccessLogPO();
        po.id = 12L;
        po.logNo = 7L;
        po.account = "138****0000";
        po.loginType = "PASSWORD";
        po.result = "SUCCESS";
        po.clientIp = "1.2.3.4";
        po.loginAt = LocalDateTime.now();
        return po;
    }

    private static ActAsLogPO actAsRow() {
        ActAsLogPO po = new ActAsLogPO();
        po.id = 13L;
        po.operatorId = "U9";
        po.targetTenantId = "T1";
        po.approvalNo = "AP1";
        po.startAt = LocalDateTime.now();
        return po;
    }

    private static ViewAsLogPO viewAsRow() {
        ViewAsLogPO po = new ViewAsLogPO();
        po.id = 14L;
        po.operatorId = "U9";
        po.targetTenantId = "T1";
        po.targetRole = "MCH_ADMIN";
        po.startAt = LocalDateTime.now();
        return po;
    }

    private static ChannelApiLogPO channelRow() {
        ChannelApiLogPO po = new ChannelApiLogPO();
        po.id = 15L;
        po.channelCode = "WXPAY";
        po.direction = "OUTBOUND";
        po.api = "pay_transactions";
        po.success = 0;
        po.refNo = "P1";
        po.createdBy = "system";
        po.createdAt = LocalDateTime.now();
        return po;
    }

    private static SecurityEventLogPO securityRow() {
        SecurityEventLogPO po = new SecurityEventLogPO();
        po.id = 16L;
        po.eventType = "VERIFY_FAIL";
        po.level = "P1";
        po.subject = "U1";
        po.tenantId = "T1";
        po.summary = "回调验签失败";
        po.createdAt = LocalDateTime.now();
        return po;
    }

    @Test
    void login_routes_to_login_log() {
        when(loginLogRepository.searchCount(any(), any(), any(), any(), any(), any())).thenReturn(1L);
        when(loginLogRepository.search(any(), any(), any(), any(), any(), any(), anyInt(), anyInt()))
                .thenReturn(List.of(loginRow()));

        LogPage page = service().search(command(Category.LOGIN));

        assertThat(page.total()).isEqualTo(1L);
        assertThat(page.note()).isNull();
        LogEntry entry = page.list().get(0);
        assertThat(entry.operator()).isEqualTo("U1");
        assertThat(entry.module()).isEqualTo("AUTH");
        assertThat(entry.result()).isEqualTo("FAIL");
        assertThat(entry.clientIp()).isEqualTo("1.2.3.4");
    }

    @Test
    void access_act_as_view_as_route_to_their_tables() {
        when(accessLogRepository.searchCount(any(), any(), any(), any(), any(), any())).thenReturn(1L);
        when(accessLogRepository.search(any(), any(), any(), any(), any(), any(), anyInt(), anyInt()))
                .thenReturn(List.of(accessRow()));
        when(actAsLogRepository.searchCount(any(), any(), any(), any(), any(), any())).thenReturn(1L);
        when(actAsLogRepository.search(any(), any(), any(), any(), any(), any(), anyInt(), anyInt()))
                .thenReturn(List.of(actAsRow()));
        when(viewAsLogRepository.searchCount(any(), any(), any(), any(), any(), any())).thenReturn(1L);
        when(viewAsLogRepository.search(any(), any(), any(), any(), any(), any(), anyInt(), anyInt()))
                .thenReturn(List.of(viewAsRow()));

        assertThat(service().search(command(Category.ACCESS)).list().get(0).operator())
                .isEqualTo("138****0000");
        assertThat(service().search(command(Category.ACT_AS)).list().get(0).targetRef())
                .isEqualTo("AP1");
        assertThat(service().search(command(Category.VIEW_AS)).list().get(0).tenantId())
                .isEqualTo("T1");
    }

    @Test
    void channel_api_and_security_route_to_new_tables() {
        when(channelApiLogRepository.searchCount(any(), any(), any(), any(), any(), any()))
                .thenReturn(1L);
        when(channelApiLogRepository.search(any(), any(), any(), any(), any(), any(), anyInt(), anyInt()))
                .thenReturn(List.of(channelRow()));
        when(securityEventLogRepository.searchCount(any(), any(), any(), any(), any(), any()))
                .thenReturn(1L);
        when(securityEventLogRepository.search(any(), any(), any(), any(), any(), any(), anyInt(), anyInt()))
                .thenReturn(List.of(securityRow()));

        LogPage channel = service().search(command(Category.CHANNEL_API));
        assertThat(channel.total()).isEqualTo(1L);
        assertThat(channel.list().get(0).module()).isEqualTo("CHANNEL");
        assertThat(channel.list().get(0).result()).isEqualTo("FAIL");

        LogPage security = service().search(command(Category.SECURITY));
        assertThat(security.total()).isEqualTo(1L);
        assertThat(security.list().get(0).module()).isEqualTo("SECURITY");
        assertThat(security.list().get(0).action()).isEqualTo("VERIFY_FAIL");
    }

    @Test
    void export_routes_to_export_audit() {
        com.pay.milipay.govern.repository.model.ExportAuditPO po =
                new com.pay.milipay.govern.repository.model.ExportAuditPO();
        po.id = 17L;
        po.operator = "U1";
        po.exportNo = "EX1";
        po.createdAt = LocalDateTime.now();
        when(exportAuditRepository.searchScopedCount(any(), any(), any(), any(), any(), any()))
                .thenReturn(1L);
        when(exportAuditRepository.searchScoped(any(), any(), any(), any(), any(), any(), anyInt(),
                anyInt())).thenReturn(List.of(po));

        LogPage page = service().search(command(Category.EXPORT));

        assertThat(page.total()).isEqualTo(1L);
        assertThat(page.list().get(0).module()).isEqualTo("EXPORT");
        assertThat(page.list().get(0).targetRef()).isEqualTo("EX1");
    }

    @Test
    void tenant_db_categories_return_empty_page_with_note() {
        // api_log / route_decision_log 在租户库：统一检索待接线，返回空页并注明（宁缺不假）
        LogPage api = service().search(command(Category.API));
        assertThat(api.total()).isZero();
        assertThat(api.list()).isEmpty();
        assertThat(api.note()).contains("api_log");

        LogPage route = service().search(command(Category.ROUTE_DECISION));
        assertThat(route.total()).isZero();
        assertThat(route.list()).isEmpty();
        assertThat(route.note()).contains("route_decision_log");
    }

    @Test
    void window_limit_applies_to_routed_categories_too() {
        // 31 天窗限制对路由后的类别同样生效（口径沿用）
        LocalDateTime to = LocalDateTime.now();
        assertThatThrownBy(() -> service().search(new SearchCommand(Category.SECURITY, "T1",
                null, null, null, null, null, to.minusDays(40), to, 1, 20)))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("31 天");
        assertThatThrownBy(() -> service().search(new SearchCommand(Category.CHANNEL_API, "T1",
                null, null, null, null, null, to.minusDays(40), to, 1, 20)))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("31 天");
    }

    @Test
    void detail_routes_by_category() {
        when(loginLogRepository.selectById(11L)).thenReturn(loginRow());
        when(securityEventLogRepository.selectById(16L)).thenReturn(securityRow());

        assertThat(service().detail(Category.LOGIN, 11L).operator()).isEqualTo("U1");
        assertThat(service().detail(Category.SECURITY, 16L).action()).isEqualTo("VERIFY_FAIL");
        assertThatThrownBy(() -> service().detail(Category.SECURITY, 99L))
                .isInstanceOf(BizException.class);
        assertThatThrownBy(() -> service().detail(Category.API, 1L))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("待接入");
    }

    @Test
    void categories_endpoint_contract_contains_new_values() {
        assertThat(Category.values()).contains(Category.CHANNEL_API, Category.SECURITY);
    }

    @Test
    void missing_repository_is_fail_closed_not_fabricated() {
        // 只装配 op_log 时，路由类别缺仓储 → 显式失败，不返回伪造的空页
        LogQueryService partial = new LogQueryServiceImpl(mock(OpLogRepository.class));
        assertThatThrownBy(() -> partial.search(new SearchCommand(Category.SECURITY, "T1",
                null, null, null, null, null,
                LocalDateTime.now().minusDays(1), LocalDateTime.now(), 1, 20)))
                .isInstanceOf(BizException.class);
    }
}
