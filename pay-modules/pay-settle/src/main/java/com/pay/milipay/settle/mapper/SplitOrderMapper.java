package com.pay.milipay.settle.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.pay.milipay.settle.repository.model.SplitOrderPO;
import org.apache.ibatis.annotations.Mapper;

/** SplitOrder Mapper（结算域平台库）。 */
@Mapper
public interface SplitOrderMapper extends BaseMapper<SplitOrderPO> {

    /** F02：待人工重试的回退中分账单数量（SQL 见 mapper/settle/SplitOrderMapper.xml）。 */
    int countPendingReverse(@org.apache.ibatis.annotations.Param("tenantId") String tenantId);

    /** T-03：按租户 + 分账单号取单（不依赖 Query 条件构造）。 */
    SplitOrderPO selectBySplitNo(@org.apache.ibatis.annotations.Param("tenantId") String tenantId,
                                 @org.apache.ibatis.annotations.Param("splitNo") String splitNo);

    /** T-03：按 id + 租户更新分账状态（只改状态，不重复插入分账单）。 */
    int updateStatus(@org.apache.ibatis.annotations.Param("id") Long id,
                     @org.apache.ibatis.annotations.Param("tenantId") String tenantId,
                     @org.apache.ibatis.annotations.Param("status") String status,
                     @org.apache.ibatis.annotations.Param("finishedAt") java.time.LocalDateTime finishedAt);
}
