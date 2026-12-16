package com.pay.milipay.risk.mapper;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

/** T-34 风险巡检计划生成的只读查询（SQL 在 mapper/risk/RiskJobMapper.xml）。 */
@Mapper
public interface RiskJobMapper {

    /** 按等级周期应巡检但已到期/从未巡检的商户；不写入巡检结论。 */
    List<Map<String, Object>> selectInspectionDue(@Param("now") LocalDateTime now,
                                                  @Param("limit") int limit);
}
