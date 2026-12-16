package com.pay.milipay.isolation.mybatis;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.pay.milipay.isolation.context.TenantContext;
import com.pay.milipay.isolation.sql.IsolationViolationException;
import java.lang.reflect.Proxy;
import java.sql.Connection;
import java.util.List;
import org.apache.ibatis.executor.statement.StatementHandler;
import org.apache.ibatis.mapping.BoundSql;
import org.apache.ibatis.plugin.Invocation;
import org.apache.ibatis.session.Configuration;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

/** 闸四插件装配：开关关闭时只挂载不拦截，打开后缺上下文/缺谓词一律拒绝。 */
class TenantLineGuardInterceptorTest {

    @AfterEach
    void clear() {
        TenantContext.clear();
    }

    private Invocation invocation(String sql) throws Exception {
        BoundSql boundSql = new BoundSql(new Configuration(), sql, List.of(), null);
        StatementHandler handler = (StatementHandler) Proxy.newProxyInstance(
                getClass().getClassLoader(), new Class<?>[]{StatementHandler.class},
                (proxy, method, args) -> "getBoundSql".equals(method.getName()) ? boundSql : null);
        return new Invocation(handler,
                StatementHandler.class.getMethod("prepare", Connection.class, Integer.class),
                new Object[]{null, null});
    }

    @Test
    void disabled_interceptor_does_not_inspect_sql() throws Throwable {
        TenantLineGuardInterceptor interceptor = new TenantLineGuardInterceptor(false);

        assertThat(interceptor.intercept(invocation("SELECT * FROM pay_order"))).isNull();
    }

    @Test
    void enabled_interceptor_rejects_missing_tenant_context() throws Throwable {
        TenantLineGuardInterceptor interceptor = new TenantLineGuardInterceptor(true);

        assertThatThrownBy(() -> interceptor.intercept(
                invocation("SELECT * FROM pay_order WHERE pay_no = 'P1'")))
                .isInstanceOf(IsolationViolationException.class)
                .hasMessageContaining("70300004");
    }
}
