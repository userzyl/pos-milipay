package com.pay.milipay.merchant.service;

import com.pay.milipay.contracts.channel.ChannelApplymentApi;
import com.pay.milipay.merchant.repository.model.ApplymentPO;
import java.util.Map;

/**
 * P-D3：渠道进件提交、查询与回执落库。
 *
 * <p>只有渠道明确 FINISHED 且返回 sub_mchid 才置 ACTIVATED/ACTIVE；
 * 其它状态一律停留，未知状态码原样保存并告警。</p>
 */
public interface MerchantApplymentService {

    /**
     * 提交进件资料。
     *
     * @param fields          W18 biz 结构：JSON 顶层键值，值为 Map 时表示嵌套资料组
     *                        （如 bank_account_info）；P1-9 起接收完整资料结构
     * @param sensitiveFields 需要渠道公钥加密的字段，键支持 "{组.字段}" 点路径
     *                        （如 bank_account_info.account_name），适配器加密后写回嵌套组
     */
    ChannelApplymentApi.ChannelApplymentView submit(String tenantId, String sourceNo,
                                                    String channelCode, String businessCode,
                                                    Map<String, Object> fields,
                                                    Map<String, String> sensitiveFields);

    ChannelApplymentApi.ChannelApplymentView query(String tenantId, String sourceNo,
                                                   String channelCode, String businessCode,
                                                   String applymentId);

    /** 把回执写回进件单；仅 FINISHED + sub_mchid 才置开通。返回是否已开通。 */
    boolean applyReceipt(ApplymentPO po, ChannelApplymentApi.ChannelApplymentView view);

    /** 轮询到期未终态的进件单，返回本轮处理条数。 */
    int pollOnce(int limit);
}
