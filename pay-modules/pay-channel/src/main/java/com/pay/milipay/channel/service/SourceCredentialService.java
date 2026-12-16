package com.pay.milipay.channel.service;

import com.pay.milipay.contracts.channel.ChannelCredentialApi;
import java.util.List;

/**
 * 号源级凭证服务（§4.12.2 / §4.12.4）。
 *
 * <p>只写不读：唯一能拿到明文的方法是 {@link ChannelCredentialApi#activeCredential}，
 * 它只允许被 trade 的适配器工厂调用；本服务的其它方法一律返回 {@code CredentialView}。</p>
 */
public interface SourceCredentialService extends ChannelCredentialApi {

    /** 凭证字段校验：缺必填字段直接拒绝，不允许"存进去等下单时才失败"。 */
    void validate(RotateCommand command);

    /** 号源是否存在且归属该租户；凭证不得挂到不属于自己的号源上（§4.12.5 第 6 问）。 */
    boolean sourceOwnedBy(String tenantId, String sourceNo);

    /** 到期预警：返回 30 天内到期的凭证（供 T-ALARM 类任务扫描）。 */
    List<CredentialView> expiringWithin(String tenantId, int days);
}
