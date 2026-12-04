package com.pay.milipay.contracts.merchant;

import java.util.Optional;
import java.util.Set;

/**
 * 开放 API 应用凭据契约（P2-06 D2）。
 *
 * <p>pay-access 只通过本契约获取应用信息、签名与验签，禁止直连 mch_app/app_secret。
 * 应用密钥明文不离开 pay-merchant：签名与验签在实现方内部解密后计算，契约只返回签名结果。</p>
 */
public interface AppCredentialApi {

    String CONTRACT_VERSION = "v1";

    /**
     * 应用只读快照。
     *
     * @param appId       应用标识
     * @param tenantId    租户
     * @param mchNo       归属商户
     * @param status      ACTIVE / DISABLED
     * @param signType    应用级签名算法，本期只有 HMAC_SHA256
     * @param ipWhitelist IP 白名单；空集合表示拒绝所有调用（不是放行）
     */
    record AppSnapshot(String appId, String tenantId, String mchNo, String status, String signType,
                       Set<String> ipWhitelist) {
    }

    /** 签名结果。keyId 对应 app_secret.secret_id，用于响应头 X-Key-Id。 */
    record Signature(String keyId, String value) {
    }

    /**
     * 查询应用。
     *
     * @param appId 应用标识
     * @return 未找到返回 empty；找到则返回状态与白名单
     */
    Optional<AppSnapshot> find(String appId);

    /**
     * 平台侧签名（响应签名/回调签名）。使用当前最新有效密钥。
     *
     * @param appId     应用
     * @param canonical 待签串（由 access 层按 02/12 §3 规范化）
     * @return 签名；无可用密钥返回 empty
     */
    Optional<Signature> sign(String appId, String canonical);

    /**
     * 商户请求验签。轮换期会依次尝试所有仍有效的密钥。
     *
     * @param appId     应用
     * @param canonical 待签串
     * @param signature 请求 X-Signature
     * @return 是否通过
     */
    boolean verify(String appId, String canonical, String signature);

    /**
     * 当前平台签名使用的密钥标识（供 POST helper/ping 等只读展示）。
     *
     * @param appId 应用
     * @return 无有效密钥返回 empty
     */
    java.util.Optional<String> currentKeyId(String appId);
}
