package com.pay.milipay.archprobe.mapper;

import org.apache.ibatis.annotations.Select;

/** ArchUnit 探针 fixture（F10 #9）：mapper 接口故意使用注解 SQL。 */
public interface ProbeMapper {

    @Select("select 1")
    int one();
}
