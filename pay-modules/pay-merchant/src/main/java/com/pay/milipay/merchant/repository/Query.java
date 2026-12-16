package com.pay.milipay.merchant.repository;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import java.util.Collection;
import java.util.function.Consumer;

/** 领域查询对象：Service 只依赖本类型，不直接接触 MyBatis Wrapper。 */
public class Query<T> {
    private final QueryWrapper<T> wrapper;

    public Query() { this.wrapper = new QueryWrapper<>(); }

    private Query(QueryWrapper<T> wrapper) { this.wrapper = wrapper; }

    public Query<T> eq(String column, Object value) { wrapper.eq(column, value); return this; }
    public Query<T> ne(String column, Object value) { wrapper.ne(column, value); return this; }
    public Query<T> gt(String column, Object value) { wrapper.gt(column, value); return this; }
    public Query<T> ge(String column, Object value) { wrapper.ge(column, value); return this; }
    public Query<T> lt(String column, Object value) { wrapper.lt(column, value); return this; }
    public Query<T> le(String column, Object value) { wrapper.le(column, value); return this; }
    public Query<T> like(String column, Object value) { wrapper.like(column, value); return this; }
    public Query<T> notLike(String column, Object value) { wrapper.notLike(column, value); return this; }
    public Query<T> in(String column, Collection<?> values) { wrapper.in(column, values); return this; }
    public Query<T> in(String column, Object... values) { wrapper.in(column, values); return this; }
    public Query<T> notIn(String column, Collection<?> values) { wrapper.notIn(column, values); return this; }
    public Query<T> isNull(String column) { wrapper.isNull(column); return this; }
    public Query<T> isNotNull(String column) { wrapper.isNotNull(column); return this; }
    public Query<T> between(String column, Object lo, Object hi) { wrapper.between(column, lo, hi); return this; }
    public Query<T> apply(String sql, Object... args) { wrapper.apply(sql, args); return this; }
    public Query<T> exists(String sql) { wrapper.exists(sql); return this; }
    public Query<T> select(String... columns) { wrapper.select(columns); return this; }
    public Query<T> orderByAsc(String... columns) { for (String c : columns) wrapper.orderByAsc(c); return this; }
    public Query<T> orderByDesc(String... columns) { for (String c : columns) wrapper.orderByDesc(c); return this; }
    public Query<T> last(String sql) { wrapper.last(sql); return this; }
    public Query<T> or() { wrapper.or(); return this; }
    public Query<T> and(Consumer<Query<T>> consumer) { wrapper.and(w -> consumer.accept(new Query<>(w))); return this; }

    public String getSqlSegment() { return wrapper.getSqlSegment(); }

    public QueryWrapper<T> toWrapper() { return wrapper; }
}
