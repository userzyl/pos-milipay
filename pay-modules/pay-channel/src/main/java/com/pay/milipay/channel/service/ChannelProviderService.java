package com.pay.milipay.channel.service;

import java.time.LocalDateTime;
import java.util.List;

/**
 * L0 通道商主档只读服务（S12 / 09 §9.12）。
 *
 * <p>通道商是 L1 上游转接合作方的主数据；{@code channel.upstream_code} 指向
 * {@code channel_provider.provider_no}。本表为平台域只读主数据（B 类），
 * 只提供列表/详情查询，不提供写端点（维护走主数据变更流程）。</p>
 */
public interface ChannelProviderService {

    /** 通道商视图（只读主数据字段，无敏感列）。 */
    record ProviderView(String providerNo, String providerName, String status,
                        String apiBaseline, String remark,
                        LocalDateTime createdAt, LocalDateTime updatedAt,
                        String createdBy, String updatedBy) {
    }

    /** 列表（可按 status 过滤；按 provider_no 升序稳定排序）。 */
    List<ProviderView> providers(String status);

    /** 详情；不存在抛 RESOURCE_NOT_FOUND。 */
    ProviderView provider(String providerNo);
}
