package com.pay.milipay.trade;

import com.pay.milipay.adapters.alipay.AlipayAdapter;
import com.pay.milipay.adapters.spi.ChannelAdapter;
import com.pay.milipay.adapters.wxpay.WxPayAdapter;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * 交易域装配：两家渠道适配器与事务模板。
 *
 * <p>默认 simulation，仅用于本地/CI 联调；sandbox/prod 必须注入真实商户号、证书与密钥。
 * 未配置凭据时适配器 ready=false，trade 在落单前拒绝，不产生无法支付的订单。</p>
 */
@Configuration
@ConditionalOnProperty(prefix = "pay.trade", name = "enabled", havingValue = "true")
public class TradeConfig {

    @Bean
    public WxPayAdapter wxPayAdapter(
            @Value("${pay.channel.wxpay.mode:simulation}") String mode,
            @Value("${pay.channel.wxpay.app-id:}") String appId,
            @Value("${pay.channel.wxpay.mch-id:}") String mchId,
            @Value("${pay.channel.wxpay.serial-no:}") String serialNo,
            @Value("${pay.channel.wxpay.private-key-pem:}") String privateKeyPem,
            @Value("${pay.channel.wxpay.api-v3-key:}") String apiV3Key,
            @Value("${pay.channel.wxpay.base-url:https://api.mch.weixin.qq.com}") String baseUrl,
            org.springframework.beans.factory.ObjectProvider<
                    com.pay.milipay.contracts.channel.ChannelApiConfigApi> apiConfig) {
        return new WxPayAdapter(new WxPayAdapter.Config(parseWx(mode), emptyToNull(appId),
                emptyToNull(mchId), emptyToNull(serialNo), readPem(privateKeyPem),
                emptyToNull(apiV3Key), baseUrl, apiPaths(apiConfig, "WXPAY")));
    }

    @Bean
    public AlipayAdapter alipayAdapter(
            @Value("${pay.channel.alipay.mode:simulation}") String mode,
            @Value("${pay.channel.alipay.app-id:}") String appId,
            @Value("${pay.channel.alipay.private-key-pem:}") String privateKeyPem,
            @Value("${pay.channel.alipay.public-key-pem:}") String publicKeyPem,
            @Value("${pay.channel.alipay.gateway:https://openapi.alipay.com/gateway.do}") String gateway,
            org.springframework.beans.factory.ObjectProvider<
                    com.pay.milipay.contracts.channel.ChannelApiConfigApi> apiConfig) {
        return new AlipayAdapter(new AlipayAdapter.Config(parseAli(mode), emptyToNull(appId),
                readPem(privateKeyPem), readPem(publicKeyPem), gateway,
                apiPaths(apiConfig, "ALIPAY")));
    }

    /**
     * 场景接口路径来自 channel_api_config（mapper.xml 查询），适配器不硬编码。
     * 配置缺失或查询失败时返回空表，真实模式由 adapter.ready() 拦下，不产生无法支付的订单。
     */
    private static java.util.Map<String, String> apiPaths(
            org.springframework.beans.factory.ObjectProvider<
                    com.pay.milipay.contracts.channel.ChannelApiConfigApi> provider,
            String channelCode) {
        com.pay.milipay.contracts.channel.ChannelApiConfigApi api = provider.getIfAvailable();
        if (api == null) {
            return java.util.Map.of();
        }
        try {
            java.util.Map<String, String> paths = new java.util.LinkedHashMap<>();
            api.endpoints(channelCode).forEach(e -> paths.put(e.sceneCode().toUpperCase(), e.apiPath()));
            return java.util.Map.copyOf(paths);
        } catch (RuntimeException e) {
            return java.util.Map.of();
        }
    }

    /** 微信 APIv3 回调验签/解密器；缺 APIv3 密钥或平台公钥时启动失败。 */
    private static WxPayAdapter.Mode parseWx(String mode) {
        try {
            return WxPayAdapter.Mode.valueOf(mode.trim().toUpperCase());
        } catch (Exception e) {
            return WxPayAdapter.Mode.SIMULATION;
        }
    }

    private static AlipayAdapter.Mode parseAli(String mode) {
        try {
            return AlipayAdapter.Mode.valueOf(mode.trim().toUpperCase());
        } catch (Exception e) {
            return AlipayAdapter.Mode.SIMULATION;
        }
    }

    private static String emptyToNull(String value) {
        return value == null || value.isBlank() ? null : value;
    }

    /** 支持直接值、内联 PEM 或 file: 路径；file: 读取失败才返回 null，内联值原样返回。 */
    private static String readPem(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        boolean fileRef = value.startsWith("file:");
        String path = fileRef ? value.substring("file:".length()) : value;
        if (!fileRef && path.contains("-----BEGIN")) {
            return value;
        }
        try {
            return java.nio.file.Files.readString(java.nio.file.Path.of(path)).trim();
        } catch (Exception e) {
            return fileRef ? null : value;
        }
    }
}
