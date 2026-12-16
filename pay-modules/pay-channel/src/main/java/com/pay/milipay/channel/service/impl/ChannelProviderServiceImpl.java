package com.pay.milipay.channel.service.impl;

import com.pay.milipay.channel.repository.ChannelProviderRepository;
import com.pay.milipay.channel.repository.Query;
import com.pay.milipay.channel.repository.model.ChannelProviderPO;
import com.pay.milipay.channel.service.ChannelProviderService;
import com.pay.milipay.common.error.BizException;
import com.pay.milipay.common.error.CommonErrorCode;
import java.util.List;
import java.util.Locale;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

/**
 * L0 通道商主档只读查询（S12 / V109）。平台域表（SHARED_READONLY），
 * 查询只允许平台主体调用（控制器 requirePlatform），无写端点。
 */
@Service
@ConditionalOnProperty(prefix = "pay.channel", name = "enabled", havingValue = "true")
public class ChannelProviderServiceImpl implements ChannelProviderService {

    private final ChannelProviderRepository repository;

    public ChannelProviderServiceImpl(ChannelProviderRepository repository) {
        this.repository = repository;
    }

    @Override
    public List<ProviderView> providers(String status) {
        Query<ChannelProviderPO> query = new Query<ChannelProviderPO>()
                .orderByAsc("provider_no");
        if (status != null && !status.isBlank()) {
            query.eq("status", status.trim().toUpperCase(Locale.ROOT));
        }
        return repository.selectList(query).stream().map(ChannelProviderServiceImpl::toView).toList();
    }

    @Override
    public ProviderView provider(String providerNo) {
        if (providerNo == null || providerNo.isBlank()) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        ChannelProviderPO po = repository.selectOne(new Query<ChannelProviderPO>()
                .eq("provider_no", providerNo.trim()).last("LIMIT 1"));
        if (po == null) {
            throw new BizException(CommonErrorCode.RESOURCE_NOT_FOUND, "通道商不存在：" + providerNo);
        }
        return toView(po);
    }

    private static ProviderView toView(ChannelProviderPO po) {
        return new ProviderView(po.providerNo, po.providerName, po.status,
                po.apiBaseline, po.remark, po.createdAt, po.updatedAt,
                po.createdBy, po.updatedBy);
    }
}
