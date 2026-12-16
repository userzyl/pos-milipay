package com.pay.milipay.merchant.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.pay.milipay.merchant.repository.model.DirectAgreementHistoryPO;
import org.apache.ibatis.annotations.Mapper;

/** direct_agreement_history 持久层 CRUD；复杂查询一律 XML。 */
@Mapper
public interface DirectAgreementHistoryMapper extends BaseMapper<DirectAgreementHistoryPO> {
}
