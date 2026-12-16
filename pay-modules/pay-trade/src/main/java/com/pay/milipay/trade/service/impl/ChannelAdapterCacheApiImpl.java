package com.pay.milipay.trade.service.impl;

import com.pay.milipay.contracts.channel.ChannelAdapterCacheApi;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

/** S12：适配器缓存失效实现（凭证轮换/启停后由渠道域调用，懒重建）。 */
@Service
@ConditionalOnProperty(prefix = "pay.trade", name = "enabled", havingValue = "true")
public class ChannelAdapterCacheApiImpl implements ChannelAdapterCacheApi {

    @Override
    public void invalidateAll() {
        AdapterFactoryHolder.get().clear();
    }
}
