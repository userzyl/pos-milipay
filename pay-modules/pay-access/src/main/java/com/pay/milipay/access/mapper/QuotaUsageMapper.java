package com.pay.milipay.access.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.pay.milipay.access.entity.QuotaUsagePO;
import java.time.LocalDate;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

/** 配额用量 Mapper：日聚合行需在事务内加行锁后判断并累加。 */
@Mapper
public interface QuotaUsageMapper extends BaseMapper<QuotaUsagePO> {

    /**
     * 锁定当日用量行。无记录返回 null，由服务在事务内插入首行。
     * FOR UPDATE 防止并发请求同时看到 used=limit-1 而超额放行。
     */
    @Select("SELECT * FROM quota_usage WHERE app_id = #{appId} AND stat_date = #{statDate} FOR UPDATE")
    QuotaUsagePO lock(@Param("appId") String appId, @Param("statDate") LocalDate statDate);
}
