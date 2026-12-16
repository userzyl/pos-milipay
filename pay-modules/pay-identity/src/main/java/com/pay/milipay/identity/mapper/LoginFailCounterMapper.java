package com.pay.milipay.identity.mapper;

import java.time.LocalDateTime;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

/**
 * §3.11.5（第 630 行）登录失败计数：按「账号 + IP」双维度。
 *
 * <p>账号维度写 {@code ip='*'} 一行，IP 维度写 {@code user_no='*'} 一行。
 * SQL 在 {@code mapper/identity/LoginFailCounterMapper.xml}（F10 §12.1 #9）。</p>
 */
@Mapper
public interface LoginFailCounterMapper {

    /** 原子累加（INSERT ... ON DUPLICATE KEY UPDATE），避免"先查再写"并发丢计数。 */
    int bump(@Param("tenantId") String tenantId, @Param("userNo") String userNo,
             @Param("ip") String ip, @Param("at") LocalDateTime at);

    Integer failCount(@Param("userNo") String userNo, @Param("ip") String ip);

    LocalDateTime lockedUntil(@Param("userNo") String userNo, @Param("ip") String ip);

    int markLocked(@Param("userNo") String userNo, @Param("ip") String ip,
                   @Param("until") LocalDateTime until);

    /** 登录成功后清零该账号维度。 */
    int resetForAccount(@Param("userNo") String userNo);

    /** F12 P2：登录成功后清零该 IP 维度（user_no='*' 的共用行）。 */
    int resetForIp(@Param("ip") String ip);
}
