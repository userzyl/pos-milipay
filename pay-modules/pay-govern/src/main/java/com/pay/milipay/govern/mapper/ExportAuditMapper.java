package com.pay.milipay.govern.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.pay.milipay.govern.repository.model.ExportAuditPO;
import java.time.LocalDateTime;
import java.util.List;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

/** export_audit 平台库 Mapper。 */
@Mapper
public interface ExportAuditMapper extends BaseMapper<ExportAuditPO> {

    List<ExportAuditPO> searchScoped(@Param("tenantId") String tenantId,
                                     @Param("operator") String operator,
                                     @Param("keyword") String keyword,
                                     @Param("result") String result,
                                     @Param("from") LocalDateTime from,
                                     @Param("to") LocalDateTime to,
                                     @Param("offset") int offset,
                                     @Param("limit") int limit);

    long countScoped(@Param("tenantId") String tenantId,
                     @Param("operator") String operator,
                     @Param("keyword") String keyword,
                     @Param("result") String result,
                     @Param("from") LocalDateTime from,
                     @Param("to") LocalDateTime to);
}
