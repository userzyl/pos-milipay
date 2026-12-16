package com.pay.milipay.govern.service;

import org.springframework.scheduling.support.CronExpression;

/** Cron 表达式校验（Spring 依赖，放 service 层，保持 domain 纯 Java）。 */
public final class JobCronValidator {

    private JobCronValidator() {
    }

    public static boolean validCron(String cron) {
        return cron != null && CronExpression.isValidExpression(cron);
    }
}
