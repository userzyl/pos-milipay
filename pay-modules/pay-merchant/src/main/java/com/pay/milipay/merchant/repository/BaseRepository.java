package com.pay.milipay.merchant.repository;


import java.io.Serializable;
import java.util.Collection;
import java.util.List;

/** 业务数据层最小 CRUD 契约；实现类委托 MyBatis Mapper。 */
public interface BaseRepository<T> {
    int insert(T entity);
    int deleteById(Serializable id);
    int delete(Query<T> queryWrapper);
    int deleteBatchIds(Collection<?> idList);
    int updateById(T entity);
    int update(T entity, Update<T> updateWrapper);
    T selectById(Serializable id);
    List<T> selectBatchIds(Collection<? extends Serializable> idList);
    T selectOne(Query<T> queryWrapper);
    List<T> selectList(Query<T> queryWrapper);
    Long selectCount(Query<T> queryWrapper);
}
