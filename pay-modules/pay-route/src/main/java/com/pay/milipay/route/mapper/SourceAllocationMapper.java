package com.pay.milipay.route.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.pay.milipay.route.repository.model.SourceAllocationPO;
import java.util.List;
import org.apache.ibatis.annotations.Mapper;

@Mapper
public interface SourceAllocationMapper extends BaseMapper<SourceAllocationPO> {

    /** P-D1：某号源当前生效的商户分配（SQL 见 mapper/route/SourceAllocationMapper.xml）。 */
    List<SourceAllocationPO> selectActiveBySource(
            @org.apache.ibatis.annotations.Param("sourceNo") String sourceNo);
}
