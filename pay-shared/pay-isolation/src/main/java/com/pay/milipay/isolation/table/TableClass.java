package com.pay.milipay.isolation.table;

/**
 * 表分类（02/05 §2、02/14 §1）。不存在 D 类。
 */
public enum TableClass {

    /** 租户私有业务数据，必带 tenant_id。 */
    TENANT_PRIVATE("A"),
    /** 租户共享配置，平台维护、租户只读。 */
    SHARED_READONLY("B"),
    /** 平台内部运维数据，仅平台角色访问。 */
    PLATFORM_OPS("C"),
    /** 资源型数据，带 owner_tenant_id。 */
    RESOURCE_OWNED("E"),
    /** 全局唯一事实，不按租户复制。 */
    GLOBAL_FACT("F");

    private final String code;

    TableClass(String code) {
        this.code = code;
    }

    public String code() {
        return code;
    }

    public boolean requiresTenantColumn() {
        return this == TENANT_PRIVATE || this == RESOURCE_OWNED;
    }

    public String tenantColumn() {
        return this == RESOURCE_OWNED ? "owner_tenant_id" : "tenant_id";
    }
}
