package com.pay.milipay.recon;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * 对账告警巡检调度开关。仅 {@code pay.recon.enabled=true} 时启用。
 *
 * <p>与 pay-notify 的 {@code NotifyConfig} 同款写法：{@code @EnableScheduling} 多次声明是幂等的，
 * 但两个模块都各自声明可以保证"只开 recon 不开 notify"时 25h 告警仍然按时跑。</p>
 */
@Configuration
@EnableScheduling
@ConditionalOnProperty(prefix = "pay.recon", name = "enabled", havingValue = "true")
public class ReconSchedulingConfig {
}
