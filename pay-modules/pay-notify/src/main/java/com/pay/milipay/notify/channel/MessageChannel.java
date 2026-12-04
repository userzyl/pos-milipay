package com.pay.milipay.notify.channel;

/** 邮件/短信通道 SPI。未配置凭据时 configured=false，调用方必须显式标记死信。 */
public interface MessageChannel {

    String channelCode();

    boolean configured();

    void send(String target, String subject, String content);
}
