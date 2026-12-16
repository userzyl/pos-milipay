package com.pay.milipay.route.mapper;

import com.pay.milipay.route.repository.model.CategoryPO;
import com.pay.milipay.route.repository.model.PartnerSourceRow;
import java.util.List;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

/**
 * S02（grant 三项校验收口）号源/类目/场景只读数据源。
 *
 * <p>全部为平台库既有表的窄投影（category / source_scene / source），
 * 只 SELECT 不写；source（E 类资源表）在平台 SYSTEM 主体下查询，与渠道域只读契约同口径。</p>
 *
 * <p>SQL 在同包路径 XML（F10 §12.1 #9 禁注解 SQL）：
 * {@code resources/com/pay/milipay/route/mapper/GrantValidationMapper.xml}，
 * 与 pay-trade IdempotencyRecordMapper.xml 同模式，由 MyBatis 同包约定加载。</p>
 */
@Mapper
public interface GrantValidationMapper {

    /** 类目字典行（含禁入与启用状态）；不存在返回 null。 */
    CategoryPO selectCategory(@Param("code") String code);

    /** 号源已开通（opened=1）的场景集合（channel_scene/能力矩阵口径）。 */
    List<String> selectOpenedScenes(@Param("sourceNo") String sourceNo);

    /** 号源当前归属租户（L1087：归属不可经分配直改）；号源不存在返回 null。 */
    String selectSourceOwner(@Param("sourceNo") String sourceNo);

    /** §4.10.4 复用提示：号源所属渠道。 */
    String selectSourceChannel(@Param("sourceNo") String sourceNo);

    /** §4.10.4 复用提示：同一归属服务商在同一渠道下已有的其他号源。 */
    List<String> selectSourceNosByOwnerAndChannel(@Param("ownerTenantId") String ownerTenantId,
                                                  @Param("channelCode") String channelCode);

    /** P-SP-13：服务商名下号源（只读，不取成本/凭证）。 */
    List<PartnerSourceRow> selectPartnerSources(@Param("ownerTenantId") String ownerTenantId);
}
