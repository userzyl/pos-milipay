package com.pay.milipay.merchant.repository.impl;


import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.pay.milipay.merchant.repository.BaseRepository;
import com.pay.milipay.merchant.repository.Query;
import com.pay.milipay.merchant.repository.Update;
import java.io.Serializable;
import java.util.Collection;
import java.util.List;

/** BaseRepository 的 MyBatis 委托实现。 */
public abstract class AbstractRepository<T, M extends BaseMapper<T>> implements BaseRepository<T> {
    protected final M mapper;
    protected AbstractRepository(M mapper) { this.mapper = mapper; }
    @Override public int insert(T entity) { return mapper.insert(entity); }
    @Override public int deleteById(Serializable id) { return mapper.deleteById(id); }
    @Override public int delete(Query<T> queryWrapper) { return mapper.delete(queryWrapper.toWrapper()); }
    @Override public int deleteBatchIds(Collection<?> idList) { return mapper.deleteBatchIds(idList); }
    @Override public int updateById(T entity) { return mapper.updateById(entity); }
    @Override public int update(T entity, Update<T> updateWrapper) { return mapper.update(entity, updateWrapper.toWrapper()); }
    @Override public T selectById(Serializable id) { return mapper.selectById(id); }
    @Override public List<T> selectBatchIds(Collection<? extends Serializable> idList) { return mapper.selectBatchIds(idList); }
    @Override public T selectOne(Query<T> queryWrapper) { return mapper.selectOne(queryWrapper.toWrapper()); }
    @Override public List<T> selectList(Query<T> queryWrapper) { return mapper.selectList(queryWrapper.toWrapper()); }
    @Override public Long selectCount(Query<T> queryWrapper) { return mapper.selectCount(queryWrapper.toWrapper()); }
}
