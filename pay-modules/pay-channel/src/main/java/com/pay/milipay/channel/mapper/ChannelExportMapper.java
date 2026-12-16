package com.pay.milipay.channel.mapper;

import java.util.List;
import java.util.Map;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

/**
 * 渠道域导出只读 SQL（§4.10.5）：分配关系、凭证到期清单。
 *
 * <p><b>凭证类只导出到期日与状态，永不导出密钥/证书/令牌</b>（§4.12.2、§4.10.5）。
 * 分配关系导出不带动成本列（成本对服务商/商户永久隐藏）。</p>
 */
@Mapper
public interface ChannelExportMapper {

    /** 分配关系（只含归属与额度，不含成本）。 */
    List<Map<String, Object>> selectAllocations(@Param("limit") int limit,
                                                @Param("offset") int offset);

    /** 凭证到期清单（只取到期日/状态，不取任何密文列）。 */
    List<Map<String, Object>> selectExpiringCredentials(@Param("limit") int limit,
                                                        @Param("offset") int offset);
}
