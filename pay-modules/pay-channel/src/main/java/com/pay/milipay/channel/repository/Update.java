package com.pay.milipay.channel.repository;

import com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper;
import java.util.Collection;
import java.util.function.Consumer;

/** 领域更新对象：Service 只依赖本类型，不直接接触 MyBatis Wrapper。 */
public class Update<T> {
    private final UpdateWrapper<T> wrapper;

    public Update() { this.wrapper = new UpdateWrapper<>(); }

    private Update(UpdateWrapper<T> wrapper) { this.wrapper = wrapper; }

    public Update<T> set(String column, Object value) { wrapper.set(column, value); return this; }
    /** 原子累加：used_today = used_today + n，避免 read-modify-write 丢更新。 */
    public Update<T> setSql(String sql) { wrapper.setSql(sql); return this; }
    public Update<T> eq(String column, Object value) { wrapper.eq(column, value); return this; }
    public Update<T> ne(String column, Object value) { wrapper.ne(column, value); return this; }
    public Update<T> gt(String column, Object value) { wrapper.gt(column, value); return this; }
    public Update<T> ge(String column, Object value) { wrapper.ge(column, value); return this; }
    public Update<T> lt(String column, Object value) { wrapper.lt(column, value); return this; }
    public Update<T> le(String column, Object value) { wrapper.le(column, value); return this; }
    public Update<T> in(String column, Collection<?> values) { wrapper.in(column, values); return this; }
    public Update<T> isNull(String column) { wrapper.isNull(column); return this; }
    public Update<T> isNotNull(String column) { wrapper.isNotNull(column); return this; }
    public Update<T> apply(String sql, Object... args) { wrapper.apply(sql, args); return this; }
    public Update<T> last(String sql) { wrapper.last(sql); return this; }
    public Update<T> or() { wrapper.or(); return this; }
    public Update<T> and(Consumer<Update<T>> consumer) { wrapper.and(w -> consumer.accept(new Update<>(w))); return this; }

    public UpdateWrapper<T> toWrapper() { return wrapper; }
}
