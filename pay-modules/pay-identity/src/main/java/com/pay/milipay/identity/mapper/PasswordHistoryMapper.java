package com.pay.milipay.identity.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.pay.milipay.identity.repository.model.PasswordHistoryPO;
import org.apache.ibatis.annotations.Mapper;

/** V58 两张新表的 Mapper：密码历史与开通补偿重试。 */
@Mapper
public interface PasswordHistoryMapper extends BaseMapper<PasswordHistoryPO> {
}
