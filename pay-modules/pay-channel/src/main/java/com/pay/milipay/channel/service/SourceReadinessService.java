package com.pay.milipay.channel.service;

import java.util.List;

/**
 * 号源就绪自检（M01 / 裁决 19）：路由不参与"缺配置"号源，但必须让运营看见缺什么。
 */
public interface SourceReadinessService {

    /**
     * 一条号源的缺项。
     *
     * @param sourceNo    号源
     * @param channelCode 渠道
     * @param missing     缺项说明（权重/成本/凭证/能力位）
     */
    record ReadinessIssue(String sourceNo, String channelCode, List<String> missing) {
    }

    /** 检查全部 EFFECTIVE 号源；无缺项的不返回。 */
    List<ReadinessIssue> check();

    /**
     * 单号源自检（S01：创建号源时返回该号源的就绪清单复用本方法）。
     *
     * <p>与 {@link #check()} 同一套缺项口径（权重/成本/凭证/能力位），但不要求号源
     * 已 EFFECTIVE——新建 NOT_EFFECTIVE 号源也能拿到缺什么；号源不存在返回空。</p>
     */
    List<ReadinessIssue> checkSource(String sourceNo);
}
