package com.pay.milipay.notify;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

/** 通知轮询调度开关。仅 pay.notify.enabled=true 时启用。 */
@Configuration
@EnableScheduling
@ConditionalOnProperty(prefix = "pay.notify", name = "enabled", havingValue = "true")
public class NotifyConfig {
}
