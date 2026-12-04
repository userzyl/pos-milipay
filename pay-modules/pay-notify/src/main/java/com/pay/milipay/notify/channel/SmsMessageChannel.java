package com.pay.milipay.notify.channel;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * 短信通道（P2-09）。没有短信服务商凭据，configured=false；
 * 配置 provider-url/token 后才允许发送，发送实现待接官方 API。
 */
@Component
public class SmsMessageChannel implements MessageChannel {

    @Value("${pay.notify.sms.provider-url:}")
    private String providerUrl;

    @Value("${pay.notify.sms.token:}")
    private String token;

    @Override
    public String channelCode() {
        return "SMS";
    }

    @Override
    public boolean configured() {
        return providerUrl != null && !providerUrl.isBlank() && token != null && !token.isBlank();
    }

    @Override
    public void send(String target, String subject, String content) {
        throw new UnsupportedOperationException("SMS sender not wired; configure provider first");
    }
}
