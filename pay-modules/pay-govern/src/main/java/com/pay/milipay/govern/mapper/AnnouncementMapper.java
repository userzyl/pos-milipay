package com.pay.milipay.govern.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.pay.milipay.govern.repository.model.AnnouncementPO;
import org.apache.ibatis.annotations.Mapper;

/**
 * 公告（P 类，平台库）与发布留痕写入。
 *
 * <p>op_log 留痕已统一走 {@code LogQueryService.appendOpLog}（哈希链，与状态变更同事务），
 * 本 Mapper 不再提供裸写 op_log 的方法。</p>
 */
@Mapper
public interface AnnouncementMapper extends BaseMapper<AnnouncementPO> {
}
