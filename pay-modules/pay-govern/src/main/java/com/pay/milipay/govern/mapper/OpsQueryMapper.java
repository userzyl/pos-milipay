package com.pay.milipay.govern.mapper;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

/**
 * 运维/告警类定时任务（T-28～T-30、T-33、T-36～T-38）的只读查询与归档缺口扫描。
 *
 * <p>SQL 全部在 {@code mapper/govern/OpsQueryMapper.xml}。本 Mapper 不删除业务数据；
 * 归档/清理动作统一委托 {@code DataLifecycleActionService}（带 Legal Hold 闸门）。</p>
 */
@Mapper
public interface OpsQueryMapper {

    /** T-28：观察窗口内失败/部分成功任务按 jobCode 汇总。 */
    List<Map<String, Object>> selectJobFailures(@Param("from") LocalDateTime from);

    /** T-29：某任务最近 N 条终态状态（用于判定连续失败）。 */
    List<String> selectRecentJobStatuses(@Param("jobCode") String jobCode,
                                         @Param("limit") int limit);

    /** T-30：超时未确认的告警。 */
    List<Map<String, Object>> selectUnackedAlerts(@Param("level") String level,
                                                  @Param("before") LocalDateTime before,
                                                  @Param("limit") int limit);

    /** 未恢复告警数（T-28 指标）。 */
    long countOpenAlerts();

    /** T-33：欠费租户与欠费起始时刻。 */
    List<Map<String, Object>> selectArrearsTenants();

    /** T-36：已关闭且超过归档周期未归档的租户。 */
    List<Map<String, Object>> selectTenantsArchiveDue(@Param("before") LocalDateTime before,
                                                      @Param("limit") int limit);

    /** T-37：临近销毁期但归档缺口超过周期的租户，并带上次归档行数。 */
    List<Map<String, Object>> selectArchiveGapTenants(@Param("before") LocalDateTime before,
                                                      @Param("deadline") LocalDateTime deadline,
                                                      @Param("limit") int limit);

    /** T-38：有生命周期记录、可参与过期数据清理的租户。 */
    List<String> selectLifecycleTenants(@Param("limit") int limit);

    /** T-35：读取日切标记当前值（平台 ENV 层），用于幂等跳过。 */
    String selectConfigValue(@Param("scopeType") String scopeType,
                             @Param("scopeRef") String scopeRef,
                             @Param("configKey") String configKey);
}
