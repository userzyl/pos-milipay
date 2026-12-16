package com.pay.milipay.govern.mapper;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

/** 分层配置读取（F01）。SQL 在 mapper/govern/PlatformConfigMapper.xml。 */
@Mapper
public interface PlatformConfigMapper {

    /** 按层/归属/键取 ACTIVE 配置值（JSON 文本）。 */
    String selectEffective(@Param("layer") String layer,
                           @Param("ownerKey") String ownerKey,
                           @Param("configKey") String configKey);
}
