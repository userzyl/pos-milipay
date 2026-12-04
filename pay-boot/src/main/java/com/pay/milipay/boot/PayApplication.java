package com.pay.milipay.boot;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

/**
 * 唯一启动类。业务模块没有启动类、没有独立端口、没有独立 application.yml。
 */
@SpringBootApplication(scanBasePackages = "com.pay.milipay")
@ConfigurationPropertiesScan
public class PayApplication {

    public static void main(String[] args) {
        SpringApplication.run(PayApplication.class, args);
    }
}
