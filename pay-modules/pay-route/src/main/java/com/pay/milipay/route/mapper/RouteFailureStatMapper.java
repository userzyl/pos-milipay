package com.pay.milipay.route.mapper;

import com.pay.milipay.route.repository.model.RouteSourceActivityPO;
import java.time.LocalDateTime;
import java.util.List;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

/**
 * S02（自动降级）失败率统计只读数据源：pay_order 状态（T-39）。
 *
 * <p>只 SELECT；失败口径 = 业务状态 FAILED（CLOSED 是商户侧关单，不计失败）。
 * created_at 谓词保证 pay_order 分区裁剪与 idx_3(source_id, created_at) 命中；
 * 平台 SYSTEM 主体（任务执行统一以平台域运行，SEC-01）下允许无租户谓词的聚合查询。</p>
 *
 * <p>SQL 在同包路径 XML（F10 §12.1 #9 禁注解 SQL）：
 * {@code resources/com/pay/milipay/route/mapper/RouteFailureStatMapper.xml}，
 * 与 pay-trade IdempotencyRecordMapper.xml 同模式，由 MyBatis 同包约定加载。</p>
 */
@Mapper
public interface RouteFailureStatMapper {

    /** 巡检发现：近 scanSince 以来有真实下单的号源（去重，只取有号源的单）。 */
    List<RouteSourceActivityPO> selectActiveSources(@Param("since") LocalDateTime since);

    /** 号源近 N 笔（按下单时间倒序）的业务状态；样本不足 N 也如实返回已有样本。 */
    List<String> selectLastStatusesBySource(@Param("sourceId") String sourceId,
                                            @Param("since") LocalDateTime since,
                                            @Param("limit") int limit);

    /** 渠道近 N 笔（按下单时间倒序）的业务状态。 */
    List<String> selectLastStatusesByChannel(@Param("channelCode") String channelCode,
                                             @Param("since") LocalDateTime since,
                                             @Param("limit") int limit);
}
