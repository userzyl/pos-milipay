package com.pay.milipay.trade.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.pay.milipay.trade.repository.model.IdempotencyRecordPO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

/**
 * IdempotencyRecord Mapper（交易域平台库）。
 *
 * <p>P1-12：{@link #tryAdvanceAttempt} 的 SQL 在接口同包路径 XML
 * （resources/com/pay/milipay/trade/mapper/IdempotencyRecordMapper.xml）中维护——
 * MapperAnnotationBuilder 注册接口时会自动加载同包 XML，不依赖 pay-boot 的
 * mapperLocations 白名单（ArchUnit 规则禁止 mapper 注解 SQL）。</p>
 */
@Mapper
public interface IdempotencyRecordMapper extends BaseMapper<IdempotencyRecordPO> {

    /**
     * P1-12：重付并发抢占。条件推进 attempt_no——仅当当前 attempt_no 等于期望值时 +1。
     * 返回 0 表示并发竞争（已被其他请求推进），调用方必须重读最新幂等记录并按重放/拒绝处理。
     * 显式带 tenant_id 谓词（闸四）。
     */
    int tryAdvanceAttempt(@Param("tenantId") String tenantId, @Param("mchNo") String mchNo,
                          @Param("idempotencyKey") String idempotencyKey,
                          @Param("expectedAttemptNo") int expectedAttemptNo);
}
