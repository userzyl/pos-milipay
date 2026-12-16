package com.pay.milipay.contracts.channel;

/**
 * S12：适配器缓存失效契约。
 *
 * <p>凭证轮换/启停后必须让进程内已装配的适配器失效，否则旧凭证最长存活到缓存 TTL。
 * 凭证变更低频，实现方采用"整表失效 + 懒重建"即满足正确性（失败不影响落库）。</p>
 */
public interface ChannelAdapterCacheApi {

    String CONTRACT_VERSION = "v1";

    /** 清空适配器缓存（下次使用按最新凭证重建）；实现方必须幂等。 */
    void invalidateAll();
}
