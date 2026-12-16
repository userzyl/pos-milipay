package com.pay.milipay.govern.service;

import com.pay.milipay.common.api.PageResult;
import com.pay.milipay.govern.repository.model.AnnouncementPO;
import java.time.LocalDateTime;
import java.util.List;

/**
 * 公告管理（GV-31 / T-116）。
 *
 * <p>状态机：DRAFT → PUBLISHED → EXPIRED。scope 为受众：PLATFORM 平台级（全租户可见），
 * SP/MCH 为对应端；tenant_id 非空时只对该租户可见。发布/下线写 op_log 留痕。</p>
 */
public interface AnnouncementService {

    record AnnouncementCommand(String annNo, String scope, String tenantId, String title,
                               String contentRef, LocalDateTime publishAt, LocalDateTime expireAt,
                               String operator) {
    }

    PageResult<AnnouncementPO> page(String scope, String status, String tenantId, String keyword,
                                    int page, int pageSize);

    AnnouncementPO detail(String annNo);

    AnnouncementPO save(AnnouncementCommand command);

    AnnouncementPO publish(String annNo, LocalDateTime publishAt, String operator);

    AnnouncementPO offline(String annNo, String operator);

    /** 已发布且当前生效、对本端/本租户可见的公告，按发布时间倒序。 */
    List<AnnouncementPO> visible(String scope, String tenantId);
}
