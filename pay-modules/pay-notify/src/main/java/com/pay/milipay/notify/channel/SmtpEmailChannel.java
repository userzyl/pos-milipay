package com.pay.milipay.notify.channel;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * SMTP 邮件通道（P2-09）。当前没有 SMTP 凭据，configured=false；
 * 配置 host/from 后才允许发送，发送实现待接入 JavaMail。
 */
@Component
public class SmtpEmailChannel implements MessageChannel {

    @Value("${pay.notify.email.host:}")
    private String host;

    @Value("${pay.notify.email.from:}")
    private String from;

    @Override
    public String channelCode() {
        return "EMAIL";
    }

    @Override
    public boolean configured() {
        return host != null && !host.isBlank() && from != null && !from.isBlank();
    }

    @Override
    public void send(String target, String subject, String content) {
        throw new UnsupportedOperationException("SMTP sender not wired; configure host/from first");
    }
}
