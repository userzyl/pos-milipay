package com.pay.milipay.trade.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.pay.milipay.trade.repository.model.QuerySchedulePO;
import java.time.LocalDateTime;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

/** query_schedule Mapper（S06）。 */
@Mapper
public interface QueryScheduleMapper extends BaseMapper<QuerySchedulePO> {

    QuerySchedulePO selectByPayNo(@Param("tenantId") String tenantId,
                                  @Param("payNo") String payNo);

    int advance(@Param("tenantId") String tenantId, @Param("payNo") String payNo,
                @Param("stage") int stage, @Param("nextQueryAt") LocalDateTime nextQueryAt,
                @Param("exhausted") int exhausted);
}
