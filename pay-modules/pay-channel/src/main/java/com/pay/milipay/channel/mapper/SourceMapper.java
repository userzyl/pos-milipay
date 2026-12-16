package com.pay.milipay.channel.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.pay.milipay.channel.repository.model.SourcePO;
import org.apache.ibatis.annotations.Mapper;

/** source 基础 CRUD；复杂查询必须显式带 tenant/owner 谓词。 */
@Mapper
public interface SourceMapper extends BaseMapper<SourcePO> {

    /** M08：按全局唯一号源码反查归属租户（凭证登记主体）。 */
    String selectOwnerBySourceNo(@org.apache.ibatis.annotations.Param("sourceNo") String sourceNo);

    /** P-D1：某服务商名下全部号源（迁移预览用）。 */
    java.util.List<SourcePO> selectByOwnerTenant(
            @org.apache.ibatis.annotations.Param("ownerTenantId") String ownerTenantId);

    /** 按号源号取单条（校验归属，避免条件构造器）。 */
    SourcePO selectBySourceNo(@org.apache.ibatis.annotations.Param("sourceNo") String sourceNo);

    /** P-D1：某号源已开通且带回执的场景码。 */
    java.util.List<String> selectOpenScenes(
            @org.apache.ibatis.annotations.Param("sourceNo") String sourceNo);
}
