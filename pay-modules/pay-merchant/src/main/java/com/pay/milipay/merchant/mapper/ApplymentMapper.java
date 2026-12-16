package com.pay.milipay.merchant.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.pay.milipay.merchant.repository.model.ApplymentPO;
import java.util.List;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

/** applyment 持久层 CRUD；复杂查询一律 XML。 */
@Mapper
public interface ApplymentMapper extends BaseMapper<ApplymentPO> {

    /** P-D3：到期轮询的未终态进件单。 */
    List<ApplymentPO> selectPollable(@Param("limit") int limit);

    /** P-D3：按业务编号取单（驳回重提沿用同一编号）。 */
    ApplymentPO selectByBusinessCode(@Param("tenantId") String tenantId,
                                     @Param("businessCode") String businessCode);

    /** P-D3：商户最近一张进件单（详情展示 applymentState/signUrl）。 */
    ApplymentPO selectLatestByMch(@Param("tenantId") String tenantId,
                                  @Param("mchNo") String mchNo);

    /** P-D3：已开通进件单，用于与渠道状态一致性巡检。 */
    List<ApplymentPO> selectActiveReceipt(@Param("limit") int limit);
}
