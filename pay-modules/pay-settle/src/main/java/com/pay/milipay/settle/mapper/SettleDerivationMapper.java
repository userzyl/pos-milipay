package com.pay.milipay.settle.mapper;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

/** FIN-02：按业务类型/科目汇总分录，用于结算派生。 */
@Mapper
public interface SettleDerivationMapper {

    List<Map<String, Object>> sumByBizType(@Param("tenantId") String tenantId,
                                           @Param("start") LocalDateTime start,
                                           @Param("end") LocalDateTime end);

    /** 账期内最后一笔交易的发生日；无交易返回 null。 */
    java.time.LocalDate lastTradeDate(@Param("tenantId") String tenantId,
                                      @Param("start") LocalDateTime start,
                                      @Param("end") LocalDateTime end);

    /** F05：按商户维度汇总。 */
    List<Map<String, Object>> sumByBizTypeMch(@Param("tenantId") String tenantId,
                                              @Param("mchNo") String mchNo,
                                              @Param("start") LocalDateTime start,
                                              @Param("end") LocalDateTime end);

    /** F05：按商户维度取最后交易日。 */
    java.time.LocalDate lastTradeDateMch(@Param("tenantId") String tenantId,
                                         @Param("mchNo") String mchNo,
                                         @Param("start") LocalDateTime start,
                                         @Param("end") LocalDateTime end);

    /** F05：待归属分录（mch_no='PLATFORM_UNASSIGNED'）。 */
    List<Map<String, Object>> selectUnassigned(@Param("tenantId") String tenantId,
                                               @Param("start") LocalDateTime start,
                                               @Param("end") LocalDateTime end);

    /** V105（T-08 日终重分配）：5901 余额非零的租户清单（biz_type=TAIL_DIFF）。 */
    /**
     * V105：5901 挂账非零的租户清单（T-08 日终重分配扫描）。
     * 方法名以 select 前缀对齐 F10 §12.1 #18 持久化 CRUD 口径（SQL 在 XML）。
     */
    List<Map<String, Object>> selectTailDiffTenants();
}
