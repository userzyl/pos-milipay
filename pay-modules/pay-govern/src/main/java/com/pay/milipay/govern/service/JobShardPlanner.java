package com.pay.milipay.govern.service;

import com.pay.milipay.common.error.BizException;
import com.pay.milipay.common.error.CommonErrorCode;
import java.util.ArrayList;
import java.util.List;
import org.springframework.scheduling.support.CronExpression;

/**
 * 任务 cron 校验与分片计划（P2-13）。分片维度：SINGLE 单实例、CHANNEL/TENANT 按枚举、
 * MOD 按哈希取模；同租户资金任务必须落同一分片由调用方保证。
 */
public final class JobShardPlanner {

    private JobShardPlanner() {
    }

    public record Shard(int shardNo, String dimension, List<String> keys) {
    }

    public static boolean validCron(String cron) {
        return cron != null && CronExpression.isValidExpression(cron);
    }

    public static List<Shard> plan(String dimension, int shardCount, List<String> keys) {
        if (shardCount < 1 || shardCount > 64) {
            throw new BizException(CommonErrorCode.PARAM_MISSING, "分片数必须在 1..64");
        }
        List<Shard> shards = new ArrayList<>();
        for (int i = 0; i < shardCount; i++) {
            shards.add(new Shard(i, dimension, new ArrayList<>()));
        }
        if ("SINGLE".equals(dimension)) {
            shards.get(0).keys().addAll(keys == null ? List.of() : keys);
            return shards;
        }
        for (String key : keys == null ? List.<String>of() : keys) {
            int index = "MOD".equals(dimension)
                    ? Math.floorMod(key.hashCode(), shardCount)
                    : Math.floorMod(keys.indexOf(key), shardCount);
            shards.get(index).keys().add(key);
        }
        return shards;
    }
}
