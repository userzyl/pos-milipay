package com.pay.milipay.govern.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.pay.milipay.govern.repository.model.OpLogPO;
import java.time.LocalDateTime;
import java.util.List;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

/**
 * op_log Mapper（平台库）。统一检索条件见 §15.6.2：
 * 时间区间、租户、操作人、模块、动作、结果、业务单号、traceId、IP。
 *
 * <p>所有查询方法都要求时间区间（列表 P95 依赖 "租户+时间" 索引），
 * 不提供无条件全表查询——避免"默认扫全表"拖垮在线库。</p>
 */
@Mapper
public interface OpLogMapper extends BaseMapper<OpLogPO> {

    /** 统一检索。{@code keyword} 同时匹配 target_ref 与 traceId。 */
    List<OpLogPO> search(@Param("tenantId") String tenantId,
                         @Param("operator") String operator,
                         @Param("module") String module,
                         @Param("action") String action,
                         @Param("keyword") String keyword,
                         @Param("from") LocalDateTime from,
                         @Param("to") LocalDateTime to,
                         @Param("offset") int offset,
                         @Param("limit") int limit);

    long searchCount(@Param("tenantId") String tenantId,
                     @Param("operator") String operator,
                     @Param("module") String module,
                     @Param("action") String action,
                     @Param("keyword") String keyword,
                     @Param("from") LocalDateTime from,
                     @Param("to") LocalDateTime to);

    /** 资金操作日志（§15.6.1 FUND_OP）：只取结算/划付/分账/分润/调账相关模块与动作。 */
    List<OpLogPO> searchFund(@Param("tenantId") String tenantId,
                             @Param("operator") String operator,
                             @Param("module") String module,
                             @Param("action") String action,
                             @Param("keyword") String keyword,
                             @Param("from") LocalDateTime from,
                             @Param("to") LocalDateTime to,
                             @Param("offset") int offset,
                             @Param("limit") int limit);

    long searchFundCount(@Param("tenantId") String tenantId,
                         @Param("operator") String operator,
                         @Param("module") String module,
                         @Param("action") String action,
                         @Param("keyword") String keyword,
                         @Param("from") LocalDateTime from,
                         @Param("to") LocalDateTime to);

    /** 单条详情；tenantId 非空时强制租户谓词（防跨租户按 id 猜测）。 */
    OpLogPO findByIdScoped(@Param("id") Long id, @Param("tenantId") String tenantId);

    /** traceId 聚合：一个 traceId 串起"请求 → 路由 → 渠道 → 回调 → 落库"。 */
    List<OpLogPO> byTraceId(@Param("traceId") String traceId);

    /** 按要求取某租户链尾（最大 log_no）的哈希，用于计算下一条 prev_hash。 */
    OpLogPO lastChainEntry(@Param("tenantId") String tenantId);

    /** 按 log_no 正序取一段链做校验。 */
    List<OpLogPO> chainSegment(@Param("tenantId") String tenantId,
                               @Param("fromLogNo") long fromLogNo,
                               @Param("limit") int limit);
}
