package com.pay.milipay.govern.mapper;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

/** §15.5 告警静默：有时限、有审批人，过期自动恢复。 */
@Mapper
public interface AlertSilenceMapper {

    int insertSilence(@Param("silenceNo") String silenceNo,
                      @Param("ruleCode") String ruleCode,
                      @Param("reason") String reason,
                      @Param("approver") String approver,
                      @Param("startAt") LocalDateTime startAt,
                      @Param("endAt") LocalDateTime endAt,
                      @Param("operator") String operator);

    Map<String, Object> findSilence(@Param("silenceNo") String silenceNo);

    long countEffective(@Param("ruleCode") String ruleCode, @Param("now") LocalDateTime now);

    int expire(@Param("now") LocalDateTime now);

    int revoke(@Param("silenceNo") String silenceNo, @Param("operator") String operator,
               @Param("now") LocalDateTime now);

    List<Map<String, Object>> list(@Param("ruleCode") String ruleCode,
                                   @Param("status") String status,
                                   @Param("offset") int offset,
                                   @Param("limit") int limit);

    long count(@Param("ruleCode") String ruleCode, @Param("status") String status);
}
