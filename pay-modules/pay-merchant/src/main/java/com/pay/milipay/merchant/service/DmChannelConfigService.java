package com.pay.milipay.merchant.service;

import com.pay.milipay.merchant.controller.dto.DmChannelConfigView;
import java.util.Map;

/**
 * 直连商户渠道接入配置（按渠道多套、版本化字段）。
 *
 * <p>安全约定：密钥类字段只写不读——查询只回掩码 `sk_****末4位`；保存时密钥留空表示「不修改」，
 * 传了才覆盖。权限由控制器按 `channel.secret.read` / `channel.secret.write` 校验。</p>
 */
public interface DmChannelConfigService {

    /** 读取该商户的全部渠道配置（未配置返回空列表）。 */
    DmChannelConfigView get(String mchNo);

    /** 新建或覆盖保存某渠道配置（按 mch_no + channel_code upsert），返回最新全量配置。 */
    DmChannelConfigView save(SaveCommand command);

    /** 删除该商户某渠道的配置（幂等：不存在也视为成功）。 */
    void delete(String mchNo, String channelCode, String operator);

    record SaveCommand(String mchNo, String channelCode, String configVersion,
                       Map<String, String> config, String operator) {
    }
}
