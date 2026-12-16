package com.pay.milipay.merchant.mapper;

import com.pay.milipay.merchant.repository.model.MerchantCategoryPO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

/** 类目只读查询（F10）。SQL 在 mapper/merchant/MerchantCategoryMapper.xml。 */
@Mapper
public interface MerchantCategoryMapper {

    MerchantCategoryPO selectByCode(@Param("categoryCode") String categoryCode);
}
