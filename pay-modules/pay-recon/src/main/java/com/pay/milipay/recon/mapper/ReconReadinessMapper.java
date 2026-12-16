package com.pay.milipay.recon.mapper;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

/** 结算前置只读数据：应有渠道清单与租户交易存在性（P1-9 / N4-P0-1/P1-2）。 */
@Mapper
public interface ReconReadinessMapper {

    /** 应有渠道清单：渠道主档中 ONLINE 的渠道，不能只从已有对账批次反推。 */
    
    List<String> findOnlineChannels();

    /** 租户在账期内是否有交易；用于判断“无对账批次”是否确实无交易。 */
    
    long countTenantTrades(@Param("tenantId") String tenantId,
                           @Param("from") LocalDateTime from,
                           @Param("to") LocalDateTime to);
}
