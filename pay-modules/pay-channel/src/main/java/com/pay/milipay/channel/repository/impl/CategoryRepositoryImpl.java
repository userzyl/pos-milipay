package com.pay.milipay.channel.repository.impl;

import com.pay.milipay.channel.repository.CategoryRepository;
import com.pay.milipay.channel.repository.model.CategoryPO;
import com.pay.milipay.channel.mapper.CategoryMapper;
import com.pay.milipay.channel.repository.impl.AbstractRepository;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Repository;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;

@Repository
@ConditionalOnProperty(prefix = "pay.channel", name = "enabled", havingValue = "true")
public class CategoryRepositoryImpl extends AbstractRepository<CategoryPO, CategoryMapper> implements CategoryRepository {

    public CategoryRepositoryImpl(CategoryMapper mapper) {
        super(mapper);
    }
}
