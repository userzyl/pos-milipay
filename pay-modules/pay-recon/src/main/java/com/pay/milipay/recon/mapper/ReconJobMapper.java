package com.pay.milipay.recon.mapper;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

/**
 * 对账定时任务（T-15 差异归属检查、T-17 月度汇总上报）的查询/汇总 SQL。
 *
 * <p>SQL 全部在 {@code mapper/recon/ReconJobMapper.xml}；对账类任务只允许新增轮次/
 * 汇总，不原地重跑首轮，也不修改已生成差异的金额。</p>
 */
@Mapper
public interface ReconJobMapper {

    /** T-15：OPEN/HANDLING 但 owner 空缺的差异（按批次汇总前先取明细）。 */
    List<Map<String, Object>> selectOwnerMissing(@Param("limit") int limit);

    /** T-17：上月有日批次的 (租户, 渠道) 作用域。 */
    List<Map<String, Object>> selectMonthTenantChannels(@Param("start") LocalDate start,
                                                        @Param("end") LocalDate end);

    /** T-17：月度汇总幂等落库（batch_no + tenant + mch 唯一）。 */
    int upsertMonthlySummary(@Param("summaryNo") String summaryNo,
                             @Param("batchNo") String batchNo,
                             @Param("tenantId") String tenantId,
                             @Param("mchNo") String mchNo,
                             @Param("platformCnt") int platformCnt,
                             @Param("platformAmount") long platformAmount,
                             @Param("channelCnt") int channelCnt,
                             @Param("channelAmount") long channelAmount,
                             @Param("delta") long delta,
                             @Param("balanced") int balanced);
}
