package com.pay.milipay.govern.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.pay.milipay.common.api.PageResult;
import com.pay.milipay.common.error.BizException;
import com.pay.milipay.govern.repository.AnnouncementRepository;
import com.pay.milipay.govern.repository.model.AnnouncementPO;
import com.pay.milipay.govern.service.impl.AnnouncementServiceImpl;
import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

/**
 * GV-31 公告领域规则：草稿/发布/下线状态机、定向范围、op_log 留痕与端侧可见性。
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class AnnouncementServiceTest {

    @Mock private AnnouncementRepository repository;
    @Mock private LogQueryService logQueryService;

    private AnnouncementService service() {
        return new AnnouncementServiceImpl(repository, new ObjectMapper(), logQueryService);
    }

    @Test
    void createDraftAssignsNumberStatusAndOperator() {
        AnnouncementService.AnnouncementCommand command = new AnnouncementService.AnnouncementCommand(
                null, "PLATFORM", null, "系统升级通知", "notice/20261206",
                LocalDateTime.of(2026, 12, 7, 9, 0), null, "U0");

        AnnouncementPO saved = service().save(command);

        assertThat(saved.annNo).startsWith("AN").hasSizeGreaterThan(6);
        assertThat(saved.status).isEqualTo("DRAFT");
        assertThat(saved.scope).isEqualTo("PLATFORM");
        assertThat(saved.createdBy).isEqualTo("U0");
        assertThat(saved.publishAt).isEqualTo(LocalDateTime.of(2026, 12, 7, 9, 0));
        verify(repository).insert(saved);
    }

    @Test
    void createRejectsInvalidScopeBlankTitleAndExpireBeforePublish() {
        assertThatThrownBy(() -> service().save(command("UNKNOWN", "标题", null, null)))
                .isInstanceOfSatisfying(BizException.class,
                        e -> assertThat(e.errorCode().code()).isEqualTo("10100001"));
        assertThatThrownBy(() -> service().save(command("MCH", " ", null, null)))
                .isInstanceOfSatisfying(BizException.class,
                        e -> assertThat(e.errorCode().code()).isEqualTo("10100001"));
        LocalDateTime publishAt = LocalDateTime.of(2026, 12, 7, 9, 0);
        assertThatThrownBy(() -> service().save(command("MCH", "标题", publishAt,
                publishAt.minusMinutes(1))))
                .isInstanceOfSatisfying(BizException.class,
                        e -> assertThat(e.errorCode().code()).isEqualTo("10100001"));
        verify(repository, never()).insert(any());
    }

    @Test
    void updateDraftClearsNullableContentRefAndRejectsPublishedEdit() {
        AnnouncementPO draft = po("AN1", "DRAFT", "MCH", "T1");
        when(repository.selectOne(any())).thenReturn(draft);

        AnnouncementPO updated = service().save(new AnnouncementService.AnnouncementCommand(
                "AN1", "MCH", "T1", "新标题", null, LocalDateTime.now().plusDays(1), null, "U0"));

        assertThat(updated).isSameAs(draft);
        verify(repository).update(eq(null), any());

        AnnouncementPO published = po("AN2", "PUBLISHED", "MCH", "T1");
        when(repository.selectOne(any())).thenReturn(published);
        assertThatThrownBy(() -> service().save(new AnnouncementService.AnnouncementCommand(
                "AN2", "MCH", "T1", "改标题", null, LocalDateTime.now(), null, "U0")))
                .isInstanceOfSatisfying(BizException.class,
                        e -> assertThat(e.errorCode().code()).isEqualTo("10500002"));
    }

    @Test
    void publishOnlyFromDraftAndWritesOpLogSnapshot() {
        AnnouncementPO draft = po("AN1", "DRAFT", "PLATFORM", null);
        draft.title = "系统升级通知";
        when(repository.selectOne(any())).thenReturn(draft);

        LocalDateTime at = LocalDateTime.of(2026, 12, 8, 10, 0);
        AnnouncementPO published = service().publish("AN1", at, "U0");

        assertThat(published.status).isEqualTo("PUBLISHED");
        assertThat(published.publishAt).isEqualTo(at);
        assertThat(published.updatedBy).isEqualTo("U0");
        verify(repository).updateById(published);

        ArgumentCaptor<String> json = ArgumentCaptor.forClass(String.class);
        verify(logQueryService).appendOpLog(any(), any(), eq("ANNOUNCEMENT"), eq("PUBLISH"),
                eq("AN1"), any(), json.capture(), any());
        assertThat(json.getValue())
                .contains("\"ann_no\":\"AN1\"")
                .contains("\"title\":\"系统升级通知\"")
                .contains("\"status\":\"PUBLISHED\"");

        AnnouncementPO already = po("AN2", "PUBLISHED", "MCH", "T1");
        when(repository.selectOne(any())).thenReturn(already);
        assertThatThrownBy(() -> service().publish("AN2", null, "U0"))
                .isInstanceOfSatisfying(BizException.class,
                        e -> assertThat(e.errorCode().code()).isEqualTo("10500002"));
    }

    @Test
    void publishRejectsWhenExpireAtNotAfterScheduledPublishAt() {
        AnnouncementPO draft = po("AN1", "DRAFT", "MCH", "T1");
        draft.expireAt = LocalDateTime.of(2026, 12, 7, 9, 0);
        when(repository.selectOne(any())).thenReturn(draft);

        assertThatThrownBy(() -> service().publish("AN1",
                LocalDateTime.of(2026, 12, 7, 10, 0), "U0"))
                .isInstanceOfSatisfying(BizException.class,
                        e -> assertThat(e.errorCode().code()).isEqualTo("10100001"));
        verify(repository, never()).updateById(any(AnnouncementPO.class));
    }

    @Test
    void offlineOnlyFromPublishedAndWritesOpLog() {
        AnnouncementPO published = po("AN1", "PUBLISHED", "MCH", "T1");
        when(repository.selectOne(any())).thenReturn(published);

        AnnouncementPO offlined = service().offline("AN1", "U0");

        assertThat(offlined.status).isEqualTo("EXPIRED");
        assertThat(offlined.expireAt).isNotNull();
        verify(logQueryService).appendOpLog(eq("T1"), any(), eq("ANNOUNCEMENT"),
                eq("OFFLINE"), eq("AN1"), any(), any(), any());

        AnnouncementPO draft = po("AN2", "DRAFT", "MCH", "T1");
        when(repository.selectOne(any())).thenReturn(draft);
        assertThatThrownBy(() -> service().offline("AN2", "U0"))
                .isInstanceOfSatisfying(BizException.class,
                        e -> assertThat(e.errorCode().code()).isEqualTo("10500002"));
    }

    @Test
    void detailMissingIsSameShape404AndBlankIsParamMissing() {
        when(repository.selectOne(any())).thenReturn(null);
        assertThatThrownBy(() -> service().detail("AN404"))
                .isInstanceOfSatisfying(BizException.class,
                        e -> assertThat(e.errorCode().code()).isEqualTo("70300002"));
        assertThatThrownBy(() -> service().detail(" "))
                .isInstanceOfSatisfying(BizException.class,
                        e -> assertThat(e.errorCode().code()).isEqualTo("10100001"));
    }

    @Test
    void pageClampsSizeAndReturnsTotalWithHasMore() {
        when(repository.selectCount(any())).thenReturn(5L);
        when(repository.selectList(any())).thenReturn(List.of(po("AN1", "DRAFT", "MCH", "T1")));

        PageResult<AnnouncementPO> result = service().page(null, null, null, null, 1, 5000);

        assertThat(result.total()).isEqualTo(5L);
        assertThat(result.list()).hasSize(1);
        assertThat(result.hasMore()).isFalse();

        when(repository.selectCount(any())).thenReturn(0L);
        when(repository.selectList(any())).thenReturn(List.of());
        PageResult<AnnouncementPO> empty = service().page(null, null, null, null, 0, 0);
        assertThat(empty.total()).isZero();
        assertThat(empty.list()).isEmpty();
    }

    @Test
    void visibleRejectsPlatformScopeOrBlankTenant() {
        assertThatThrownBy(() -> service().visible("PLATFORM", "T1"))
                .isInstanceOfSatisfying(BizException.class,
                        e -> assertThat(e.errorCode().code()).isEqualTo("70300001"));
        assertThatThrownBy(() -> service().visible("MCH", " "))
                .isInstanceOfSatisfying(BizException.class,
                        e -> assertThat(e.errorCode().code()).isEqualTo("70300001"));
    }

    @Test
    void visibleQueriesPublishedInWindowScopedToTenantOrPlatform() {
        AnnouncementPO platform = po("AN1", "PUBLISHED", "PLATFORM", null);
        when(repository.selectList(any())).thenReturn(List.of(platform));

        List<AnnouncementPO> list = service().visible("MCH", "T1");

        assertThat(list).containsExactly(platform);
        verify(repository).selectList(any());
    }

    private static AnnouncementService.AnnouncementCommand command(String scope, String title,
                                                                   LocalDateTime publishAt,
                                                                   LocalDateTime expireAt) {
        return new AnnouncementService.AnnouncementCommand(null, scope, null, title, "ref",
                publishAt, expireAt, "U0");
    }

    private static AnnouncementPO po(String annNo, String status, String scope, String tenantId) {
        AnnouncementPO po = new AnnouncementPO();
        po.annNo = annNo;
        po.status = status;
        po.scope = scope;
        po.tenantId = tenantId;
        po.title = "通知";
        po.publishAt = LocalDateTime.now();
        return po;
    }
}
