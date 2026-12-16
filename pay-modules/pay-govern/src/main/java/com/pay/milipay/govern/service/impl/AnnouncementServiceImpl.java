package com.pay.milipay.govern.service.impl;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.pay.milipay.common.api.PageResult;
import com.pay.milipay.common.error.BizException;
import com.pay.milipay.common.error.CommonErrorCode;
import com.pay.milipay.govern.repository.AnnouncementRepository;
import com.pay.milipay.govern.repository.Query;
import com.pay.milipay.govern.repository.Update;
import com.pay.milipay.govern.repository.model.AnnouncementPO;
import com.pay.milipay.govern.service.AnnouncementService;
import com.pay.milipay.govern.service.LogQueryService;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 公告管理实现。
 *
 * <p>字段与状态来自 26 T-116 / 07-7 GV-31。发布时刻 Future 表示“定时生效”：状态先
 * 置 PUBLISHED，端侧按 publish_at ≤ now 过滤。发布/下线与 op_log 同事务，避免状态
 * 已变而留痕丢失。</p>
 */
@Service
@ConditionalOnProperty(prefix = "pay.govern", name = "enabled", havingValue = "true")
public class AnnouncementServiceImpl implements AnnouncementService {

    private static final Set<String> SCOPES = Set.of("PLATFORM", "SP", "MCH");
    private static final Set<String> TENANT_SCOPES = Set.of("SP", "MCH");

    private final AnnouncementRepository repository;
    private final ObjectMapper objectMapper;
    private final LogQueryService logQueryService;

    public AnnouncementServiceImpl(AnnouncementRepository repository, ObjectMapper objectMapper,
                                   LogQueryService logQueryService) {
        this.repository = repository;
        this.objectMapper = objectMapper;
        this.logQueryService = logQueryService;
    }

    @Override
    public PageResult<AnnouncementPO> page(String scope, String status, String tenantId, String keyword,
                                           int page, int pageSize) {
        int current = Math.max(1, page);
        int size = pageSize < 1 ? PageResult.DEFAULT_PAGE_SIZE
                : Math.min(pageSize, PageResult.MAX_PAGE_SIZE);
        Query<AnnouncementPO> query = new Query<>();
        if (scope != null && !scope.isBlank()) query.eq("scope", scope);
        if (status != null && !status.isBlank()) query.eq("status", status);
        if (tenantId != null && !tenantId.isBlank()) query.eq("tenant_id", tenantId);
        if (keyword != null && !keyword.isBlank()) query.like("title", keyword);
        long total = repository.selectCount(query);
        query.orderByDesc("id").last("LIMIT " + size + " OFFSET " + (long) (current - 1) * size);
        List<AnnouncementPO> list = repository.selectList(query);
        return PageResult.of(list, total, (long) current * size < total);
    }

    @Override
    public AnnouncementPO detail(String annNo) {
        return require(annNo);
    }

    @Override
    public AnnouncementPO save(AnnouncementCommand command) {
        if (command == null) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        String scope = normalizeScope(command.scope());
        String title = requireText(command.title(), "公告标题不能为空", 128);
        String contentRef = optionalText(command.contentRef(), 128, "正文引用过长");
        String tenantId = optionalText(command.tenantId(), 32, "定向租户过长");
        LocalDateTime publishAt = command.publishAt() == null ? LocalDateTime.now() : command.publishAt();
        if (command.expireAt() != null && !command.expireAt().isAfter(publishAt)) {
            throw new BizException(CommonErrorCode.PARAM_MISSING, "失效时刻必须晚于发布时刻");
        }
        String operator = requireOperator(command.operator());

        if (command.annNo() != null && !command.annNo().isBlank()) {
            AnnouncementPO existing = require(command.annNo());
            if (!"DRAFT".equals(existing.status)) {
                throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION, "只有草稿可编辑");
            }
            // 草稿更新允许清空 content_ref/expire_at，故用 set 列而非 updateById（后者忽略 null）。
            repository.update(null, new Update<AnnouncementPO>()
                    .set("scope", scope)
                    .set("tenant_id", tenantId)
                    .set("title", title)
                    .set("content_ref", contentRef)
                    .set("publish_at", publishAt)
                    .set("expire_at", command.expireAt())
                    .set("updated_by", operator)
                    .eq("ann_no", existing.annNo));
            return require(existing.annNo);
        }

        AnnouncementPO po = new AnnouncementPO();
        po.annNo = "AN" + System.currentTimeMillis() + UUID.randomUUID().toString().substring(0, 4);
        po.scope = scope;
        po.tenantId = tenantId;
        po.title = title;
        po.contentRef = contentRef;
        po.publishAt = publishAt;
        po.expireAt = command.expireAt();
        po.status = "DRAFT";
        po.createdBy = operator;
        repository.insert(po);
        return po;
    }

    @Override
    @Transactional
    public AnnouncementPO publish(String annNo, LocalDateTime publishAt, String operator) {
        AnnouncementPO po = require(annNo);
        if (!"DRAFT".equals(po.status)) {
            throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION, "只有草稿可发布");
        }
        LocalDateTime at = publishAt == null ? LocalDateTime.now() : publishAt;
        if (po.expireAt != null && !po.expireAt.isAfter(at)) {
            throw new BizException(CommonErrorCode.PARAM_MISSING, "失效时刻必须晚于发布时刻");
        }
        po.status = "PUBLISHED";
        po.publishAt = at;
        po.updatedBy = requireOperator(operator);
        repository.updateById(po);
        logQueryService.appendOpLog(po.tenantId, po.updatedBy, "ANNOUNCEMENT", "PUBLISH",
                po.annNo, null, snapshot(po), null);
        return po;
    }

    @Override
    @Transactional
    public AnnouncementPO offline(String annNo, String operator) {
        AnnouncementPO po = require(annNo);
        if (!"PUBLISHED".equals(po.status)) {
            throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION, "只有已发布公告可下线");
        }
        po.status = "EXPIRED";
        po.expireAt = LocalDateTime.now();
        po.updatedBy = requireOperator(operator);
        repository.updateById(po);
        logQueryService.appendOpLog(po.tenantId, po.updatedBy, "ANNOUNCEMENT", "OFFLINE",
                po.annNo, null, snapshot(po), null);
        return po;
    }

    @Override
    public List<AnnouncementPO> visible(String scope, String tenantId) {
        if (!TENANT_SCOPES.contains(scope) || tenantId == null || tenantId.isBlank()) {
            throw new BizException(CommonErrorCode.NO_PERMISSION);
        }
        LocalDateTime now = LocalDateTime.now();
        return repository.selectList(new Query<AnnouncementPO>()
                .eq("status", "PUBLISHED")
                .le("publish_at", now)
                .and(w -> w.isNull("expire_at").or().gt("expire_at", now))
                // 定向给本租户，或平台级/本端全量公告；SP 端不读取 MCH 定向公告。
                .apply("(tenant_id = {0} OR (tenant_id IS NULL AND scope IN ({1},{2})))",
                        tenantId, scope, "PLATFORM")
                .orderByDesc("publish_at")
                .last("LIMIT 100"));
    }

    private AnnouncementPO require(String annNo) {
        if (annNo == null || annNo.isBlank()) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        AnnouncementPO po = repository.selectOne(new Query<AnnouncementPO>()
                .eq("ann_no", annNo).last("LIMIT 1"));
        if (po == null) {
            throw new BizException(CommonErrorCode.RESOURCE_NOT_FOUND);
        }
        return po;
    }

    private static String normalizeScope(String scope) {
        if (scope == null || !SCOPES.contains(scope)) {
            throw new BizException(CommonErrorCode.PARAM_MISSING, "公告范围非法: " + scope);
        }
        return scope;
    }

    private static String requireText(String value, String message, int maxLength) {
        if (value == null || value.isBlank()) {
            throw new BizException(CommonErrorCode.PARAM_MISSING, message);
        }
        if (value.length() > maxLength) {
            throw new BizException(CommonErrorCode.PARAM_MISSING, message + "（超长）");
        }
        return value;
    }

    private static String optionalText(String value, int maxLength, String message) {
        if (value == null || value.isBlank()) {
            return null;
        }
        if (value.length() > maxLength) {
            throw new BizException(CommonErrorCode.PARAM_MISSING, message);
        }
        return value;
    }

    private static String requireOperator(String operator) {
        if (operator == null || operator.isBlank()) {
            throw new BizException(CommonErrorCode.NO_PERMISSION);
        }
        return operator;
    }

    /** op_log.after_json：发布/下线后的可见字段快照；序列化失败不让留痕静默丢失。 */
    private String snapshot(AnnouncementPO po) {
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("ann_no", po.annNo);
        row.put("scope", po.scope);
        row.put("tenant_id", po.tenantId);
        row.put("title", po.title);
        row.put("publish_at", po.publishAt == null ? null : po.publishAt.toString());
        row.put("expire_at", po.expireAt == null ? null : po.expireAt.toString());
        row.put("status", po.status);
        try {
            return objectMapper.writeValueAsString(row);
        } catch (JsonProcessingException e) {
            throw new BizException(CommonErrorCode.PARAM_MISSING, "公告留痕序列化失败");
        }
    }
}
