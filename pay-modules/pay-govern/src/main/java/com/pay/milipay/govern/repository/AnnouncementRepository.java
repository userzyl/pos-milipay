package com.pay.milipay.govern.repository;

import com.pay.milipay.govern.repository.model.AnnouncementPO;

/**
 * 公告仓储。
 *
 * <p>公告发布/下线的 op_log 留痕已统一走 {@code LogQueryService.appendOpLog}（带哈希链），
 * 这里不再提供裸写 op_log 的入口，避免绕过链。</p>
 */
public interface AnnouncementRepository extends BaseRepository<AnnouncementPO> {
}
