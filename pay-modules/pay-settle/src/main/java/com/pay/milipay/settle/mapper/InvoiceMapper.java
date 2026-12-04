package com.pay.milipay.settle.mapper;
import com.baomidou.mybatisplus.core.mapper.BaseMapper; import com.pay.milipay.settle.entity.InvoicePO; import org.apache.ibatis.annotations.Mapper;
/** Invoice Mapper（结算域平台库）。 */
@Mapper public interface InvoiceMapper extends BaseMapper<InvoicePO> { }
