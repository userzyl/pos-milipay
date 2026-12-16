package com.pay.milipay.channel.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.pay.milipay.channel.repository.model.SourceCredentialPO;
import java.time.LocalDateTime;
import java.util.List;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

/**
 * source_credential 基础 CRUD + 号源凭证查询。
 *
 * <p>所有查询显式带 tenant_id 与 source_no 谓词：凭证作用域是号源（§4.12.2），
 * 不存在"按渠道取凭证"这种跨号源读法。</p>
 */
@Mapper
public interface SourceCredentialMapper extends BaseMapper<SourceCredentialPO> {

    /** 取某号源当前 ACTIVE 凭证；按生效时间倒序，最多一条。 */
    SourceCredentialPO selectActive(@Param("tenantId") String tenantId,
                                    @Param("sourceNo") String sourceNo);

    /** M06：按环境（PROD/SANDBOX）取 ACTIVE 凭证，非生产拿不到生产凭证。 */
    SourceCredentialPO selectActiveEnv(@Param("tenantId") String tenantId,
                                       @Param("sourceNo") String sourceNo,
                                       @Param("env") String env);

    /** 取指定版本的凭证（含 RETIRED，用于重放与审计核对）。 */
    SourceCredentialPO selectByVersion(@Param("tenantId") String tenantId,
                                       @Param("sourceNo") String sourceNo,
                                       @Param("credentialVersion") String credentialVersion);

    List<SourceCredentialPO> selectBySource(@Param("tenantId") String tenantId,
                                            @Param("sourceNo") String sourceNo);

    /** 把所有非 RETIRED 的历史版本置为 RETIRED；轮换切流时调用。 */
    int retireOthers(@Param("tenantId") String tenantId,
                     @Param("sourceNo") String sourceNo,
                     @Param("keepVersion") String keepVersion,
                     @Param("retiredAt") LocalDateTime retiredAt);
}
