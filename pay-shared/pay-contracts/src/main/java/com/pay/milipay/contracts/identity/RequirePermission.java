package com.pay.milipay.contracts.identity;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 管理接口逐方法权限码（02/06 §4，一码一接口/按钮）。
 *
 * <p>值为 {@code PermissionCodes} 中的真实码；缺失或不匹配一律 403。
 * 放在方法上优先于类上；同一方法只允许一个权限码。</p>
 */
@Target({ElementType.METHOD, ElementType.TYPE})
@Retention(RetentionPolicy.RUNTIME)
public @interface RequirePermission {
    String value();
}
