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
 * <p>只校验不补全；不注册 TenantLineInnerInterceptor。由 pay-boot 的会话工厂注册。</p>
 *
 * <p>{@code enforce=false} 时只挂载不校验（灰度开关）：存量 SQL 尚未全部补齐谓词、
 * 后台任务也未必设置平台上下文，直接硬校验会把线上查询全部打挂。开关打开前
 * 必须确认 TableRegistry 覆盖本次上线涉及的全部表。</p>
 */
@Intercepts(@Signature(type = StatementHandler.class, method = "prepare", args = {Connection.class, Integer.class}))
public class TenantLineGuardInterceptor implements Interceptor {

    private final TenantSqlGuard guard = new TenantSqlGuard();
    private final boolean enforce;

    public TenantLineGuardInterceptor(boolean enforce) {
        this.enforce = enforce;
    }

    @Override
    public Object intercept(Invocation invocation) throws Throwable {
        if (!enforce) {
            return invocation.proceed();
        }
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
