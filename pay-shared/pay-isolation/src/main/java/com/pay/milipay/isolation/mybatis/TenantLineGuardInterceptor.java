package com.pay.milipay.isolation.mybatis;

import com.pay.milipay.isolation.context.TenantContext;
import com.pay.milipay.isolation.sql.TenantSqlGuard;
import java.sql.Connection;
import org.apache.ibatis.executor.statement.StatementHandler;
import org.apache.ibatis.mapping.BoundSql;
import org.apache.ibatis.plugin.Interceptor;
import org.apache.ibatis.plugin.Intercepts;
import org.apache.ibatis.plugin.Invocation;
import org.apache.ibatis.plugin.Plugin;
import org.apache.ibatis.plugin.Signature;

/**
 * MyBatis 闸四插件：校验 SQL 是否含租户谓词，缺则抛错。
 *
 * <p>只校验不补全；不注册 TenantLineInnerInterceptor。P2 首次引入 Mapper 时由 pay-boot 装配。</p>
 */
@Intercepts(@Signature(type = StatementHandler.class, method = "prepare", args = {Connection.class, Integer.class}))
public class TenantLineGuardInterceptor implements Interceptor {

    private final TenantSqlGuard guard = new TenantSqlGuard();

    @Override
    public Object intercept(Invocation invocation) throws Throwable {
        StatementHandler handler = (StatementHandler) invocation.getTarget();
        BoundSql boundSql = handler.getBoundSql();
        guard.check(boundSql.getSql(), TenantContext.current());
        return invocation.proceed();
    }

    @Override
    public Object plugin(Object target) {
        return target instanceof StatementHandler ? Plugin.wrap(target, this) : target;
    }
}
