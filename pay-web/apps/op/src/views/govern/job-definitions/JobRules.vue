<script setup lang="ts">
/**
 * 任务定义约束说明（`JobDefinitionsView` 子组件）。
 *
 * 为什么把说明做成独立组件而不是写进注释：
 * 这些约束**必须被运维看到**，而不是只在代码里存在。
 * 把"为什么不能这么做"写在操作界面上，是减少绕过行为最便宜的手段。
 *
 * 文案按后端真实字段重写：后端没有 shard_total / last_run_* / readonly_flags，
 * 约束只来自 cron_expr、dimension、exclusive_duty、financial 与 EditCommand 的白名单。
 */
</script>

<template>
  <section class="rules">
    <h2 class="rules__title">任务定义约束的原话与理由</h2>
    <dl>
      <div>
        <dt>6 位 cron_expr</dt>
        <dd>
          秒 分 时 日 月 周。5 位表达式缺秒位，会被解析成完全不同的触发时刻；
          这类错误在日志里只表现为"任务没按预期跑"，极难回溯。后端校验 6 或 7 位，需求口径固定 6 位。
        </dd>
      </div>
      <div>
        <dt>分片维度创建后不可改</dt>
        <dd>
          后端 CreateCommand 有 dimension（CHANNEL / MOD / TENANT / SINGLE），EditCommand 没有该字段；
          后端也没有分片数 shard_total。维度变更必须发版，走发布流程而不是页面编辑。
        </dd>
      </div>
      <div>
        <dt>唯一职责 exclusive_duty</dt>
        <dd>
          字段非空表示任务承担唯一职责。停用请求带 job_code 走 /definition/disable，
          服务端会检查同职责是否还有其他启用任务；若没有则拒绝停用，避免该类单据无人处理。
        </dd>
      </div>
      <div>
        <dt>资金类 financial 双人</dt>
        <dd>
          新建、启用与改 cron 都要求提交人 ≠ 确认人；资金类改 cron 还需审批单号 op_no。
          资金类新建默认 DISABLED，启用是带 confirmer 的独立动作，不在创建时一并完成。
        </dd>
      </div>
      <div>
        <dt>归档类禁重跑</dt>
        <dd>
          归档类任务只补不删，重跑会破坏归档一致性。本页不提供重跑入口；
          执行记录页的重跑按 §15.4.3 的额外审批规则处理。
        </dd>
      </div>
    </dl>
  </section>
</template>

<style scoped>
.rules {
  padding: var(--space-4) var(--space-5);
  margin-top: var(--space-4);
  background: var(--panel-2);
  border: 1px solid var(--border);
  border-radius: var(--radius-md);
}

.rules__title {
  margin: 0 0 var(--space-3);
  color: var(--ink-1);
  font-weight: 600;
  font-size: var(--text-section);
}

dl {
  display: grid;
  gap: var(--space-3);
  grid-template-columns: repeat(auto-fit, minmax(260px, 1fr));
  margin: 0;
}

dt {
  margin-bottom: 2px;
  color: var(--ink-1);
  font-weight: 600;
  font-size: var(--text-body);
}

dd {
  margin: 0;
  color: var(--ink-2);
  font-size: var(--text-label);
  line-height: 1.7;
}
</style>
