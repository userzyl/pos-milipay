package com.pay.milipay.govern.mapper;
import com.baomidou.mybatisplus.core.mapper.BaseMapper; import com.pay.milipay.govern.repository.model.TicketPO; import org.apache.ibatis.annotations.Mapper;
/** Ticket Mapper（治理域平台库）。 */
@Mapper public interface TicketMapper extends BaseMapper<TicketPO> { }
