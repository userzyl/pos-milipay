package com.pay.milipay.trade.service.impl;

import com.pay.milipay.adapters.factory.ChannelAdapterFactory;

/**
 * S12：适配器工厂进程内单例持有者。
 *
 * <p>下单链路与缓存失效契约必须操作<b>同一个</b>工厂实例，否则"失效"落在另一个
 * 实例上等于没做。工厂本身无状态依赖，静态单例即可。</p>
 */
final class AdapterFactoryHolder {

    private static final ChannelAdapterFactory INSTANCE = new ChannelAdapterFactory();

    private AdapterFactoryHolder() {
    }

    static ChannelAdapterFactory get() {
        return INSTANCE;
    }
}
