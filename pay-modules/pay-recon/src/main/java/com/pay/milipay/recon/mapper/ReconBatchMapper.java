package com.pay.milipay.recon.mapper;
import com.baomidou.mybatisplus.core.mapper.BaseMapper; import com.pay.milipay.recon.repository.model.ReconBatchPO; import org.apache.ibatis.annotations.Mapper;
/** ReconBatch Mapper（对账域平台库）。 */
@Mapper public interface ReconBatchMapper extends BaseMapper<ReconBatchPO> { }
