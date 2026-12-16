package com.pay.milipay.merchant.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.pay.milipay.merchant.repository.model.SettlementAccountPO;
import org.apache.ibatis.annotations.Mapper;

/** settlement_account 基础 CRUD；复杂查询必须显式带 tenant 谓词。 */
@Mapper
public interface SettlementAccountMapper extends BaseMapper<SettlementAccountPO> {

    /** F09：锁定读取当前生效账户。 */
    SettlementAccountPO selectEffectiveForUpdate(@org.apache.ibatis.annotations.Param("tenantId") String tenantId,
                                                 @org.apache.ibatis.annotations.Param("ownerType") String ownerType,
                                                 @org.apache.ibatis.annotations.Param("ownerNo") String ownerNo);

    /** F09：锁定读取待复核账户。 */
    SettlementAccountPO selectPendingForUpdate(@org.apache.ibatis.annotations.Param("tenantId") String tenantId,
                                               @org.apache.ibatis.annotations.Param("ownerType") String ownerType,
                                               @org.apache.ibatis.annotations.Param("ownerNo") String ownerNo);

    /** F09：按记录号读取。 */
    SettlementAccountPO selectByAccountId(@org.apache.ibatis.annotations.Param("tenantId") String tenantId,
                                          @org.apache.ibatis.annotations.Param("accountId") String accountId);

    /** F09：待复核清单。 */
    java.util.List<SettlementAccountPO> selectPendingByTenant(
            @org.apache.ibatis.annotations.Param("tenantId") String tenantId);

    /** S03：该主体最近一次申请时刻（含所有状态，用于冷静期）。 */
    java.time.LocalDateTime selectLastAppliedAt(
            @org.apache.ibatis.annotations.Param("tenantId") String tenantId,
            @org.apache.ibatis.annotations.Param("ownerType") String ownerType,
            @org.apache.ibatis.annotations.Param("ownerNo") String ownerNo);
}
