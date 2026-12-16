package com.pay.milipay.merchant.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.pay.milipay.merchant.repository.model.MchProfilePO;
import org.apache.ibatis.annotations.Mapper;

/** mch_profile 基础 CRUD；复杂查询必须显式带 tenant 谓词。 */
@Mapper
public interface MchProfileMapper extends BaseMapper<MchProfilePO> {

    /** S04：服务商变更时按"商户租户 = 商户号"定位，避免旧条件恒为空。 */
    MchProfilePO selectOwnedMerchant(@org.apache.ibatis.annotations.Param("mchNo") String mchNo,
                                     @org.apache.ibatis.annotations.Param("spNo") String spNo);

    /** P-D3 → F14：渠道进件开通后回写报备状态为 REPORTED。 */
    int updateReportStatus(@org.apache.ibatis.annotations.Param("tenantId") String tenantId,
                           @org.apache.ibatis.annotations.Param("mchNo") String mchNo,
                           @org.apache.ibatis.annotations.Param("reportStatus") String reportStatus);

    /** S04 / 裁决 20：只读列出 tenant_id 与 mch_no 不一致的存量脏数据（不改数据）。 */
    java.util.List<MchProfilePO> selectTenantMismatch();
}
