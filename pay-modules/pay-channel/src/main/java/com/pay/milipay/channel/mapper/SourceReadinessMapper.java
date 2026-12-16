package com.pay.milipay.channel.mapper;

import com.pay.milipay.channel.repository.model.SourcePO;
import java.util.List;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

/**
 * 号源就绪自检（M01）。所有 SQL 在 {@code mapper/channel/SourceReadinessMapper.xml}。
 *
 * <p>检查项：路由权重、生效成本版本、ACTIVE 凭证、能力矩阵支持行。只读，不写业务数据。</p>
 */
@Mapper
public interface SourceReadinessMapper {

    /** 全部 EFFECTIVE 号源（只取自检需要的列）。 */
    List<SourcePO> selectEffectiveSources();

    /** 是否有生效权重行。 */
    int countEffectiveWeight(@Param("sourceNo") String sourceNo);

    /** 是否有生效成本版本（号源级优先，渠道级兜底）。 */
    int countEffectiveCost(@Param("channelCode") String channelCode,
                           @Param("sourceNo") String sourceNo);

    /** 是否有 ACTIVE 凭证。 */
    int countActiveCredential(@Param("sourceNo") String sourceNo);

    /** 能力矩阵是否有该渠道任一 supported=1 行。 */
    int countSupportedCapability(@Param("channelCode") String channelCode);

    /**
     * S01 停用闸门：该号源是否仍有 EFFECTIVE 路由权重版本。
     * 版本化后口径：不看 effective_from（未来生效的版本同样是活版本，停用前必须一并摘除）。
     */
    int countActiveWeightVersion(@Param("sourceNo") String sourceNo);

    /** 单号源行（就绪自检 checkSource 用，只取自检需要的列）。 */
    SourcePO selectSourceByNo(@Param("sourceNo") String sourceNo);
}
