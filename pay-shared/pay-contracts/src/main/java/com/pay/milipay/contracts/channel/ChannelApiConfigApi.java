package com.pay.milipay.contracts.channel;

import java.util.List;
import java.util.Optional;

/**
 * 渠道接口地址配置（TRD-08）。适配器不持有配置，只按场景向本接口取路径；
 * 数据来源为 channel_api_config（mapper.xml 查询），禁止在适配器或 application.yml 硬编码。
 *
 * <p>同一场景在直连模式（DIRECT）与微信服务商模式（PARTNER）下的路径不同：
 * 服务商模式必须是 {@code /v3/pay/partner/*}。{@link Endpoint#mode()} 为空视为 DIRECT，
 * 保持既有调用方零改动。</p>
 */
public interface ChannelApiConfigApi {

    /** 直连模式。 */
    String MODE_DIRECT = "DIRECT";

    /** 微信服务商模式。 */
    String MODE_PARTNER = "PARTNER";

    record Endpoint(String channelCode, String sceneCode, String apiPath, String httpMethod,
                    String contentType, String mode) {

        public Endpoint {
            mode = mode == null || mode.isBlank() ? MODE_DIRECT : mode;
        }

        /** 兼容旧 5 参调用：视为直连模式。 */
        public Endpoint(String channelCode, String sceneCode, String apiPath, String httpMethod,
                        String contentType) {
            this(channelCode, sceneCode, apiPath, httpMethod, contentType, MODE_DIRECT);
        }

        /** 服务商模式路径必须以 {@code /v3/pay/partner/} 开头（§4.11.7 红线 3）。 */
        public boolean isValidPartnerPath() {
            return MODE_PARTNER.equalsIgnoreCase(mode)
                    && apiPath != null && apiPath.startsWith("/v3/pay/partner/");
        }
    }

    Optional<Endpoint> endpoint(String channelCode, String sceneCode);

    /** 指定模式取路径；模式为空视为 DIRECT。 */
    Optional<Endpoint> endpoint(String channelCode, String sceneCode, String mode);

    /** 直连模式全部场景；保持旧调用方语义。 */
    List<Endpoint> endpoints(String channelCode);

    /** 指定模式全部场景。 */
    List<Endpoint> endpoints(String channelCode, String mode);
}
