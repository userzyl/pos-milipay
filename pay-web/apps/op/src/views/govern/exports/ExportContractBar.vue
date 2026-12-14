<script setup lang="ts">
import { EXPORT_IDEMPOTENT_MINUTES, EXPORT_SYNC_ROW_LIMIT, EXPORT_VALID_DAYS } from '@/api/export-center'

/**
 * 导出契约条（需求 §3.12.3）。
 *
 * 四个数字必须常驻在筛选区旁边，而不是只写在常量文件与文档里：
 * 运营在"为什么点了两次只有一个文件""为什么链接打不开"之前就该看到线在哪。
 * 单独成组件是因为它是**对外承诺**，列表与表单怎么变，这段都不该跟着改。
 */
const contract: readonly { value: string; label: string; note: string }[] = [
  {
    value: `${EXPORT_SYNC_ROW_LIMIT} 行`,
    label: '同步 / 异步分界线',
    note: `不超过 ${EXPORT_SYNC_ROW_LIMIT} 行当场下载；超过转异步任务，生成完成后在下方任务列表下载`
  },
  {
    value: `${EXPORT_VALID_DAYS} 天`,
    label: '下载链接有效期',
    note: '过期链接不再可下载，需重新导出并生成新文件（哈希随之改变）'
  },
  {
    value: `${EXPORT_IDEMPOTENT_MINUTES} 分钟`,
    label: '幂等窗口',
    note: '同一筛选 + 同一操作人重复提交返回同一任务号，不重复生成文件与审计'
  },
  {
    value: '哈希 · 次数 · 水印',
    label: '文件可核对',
    note: '每个文件带哈希与下载次数；首行与页脚写「导出人 + 导出时间 + 任务号」'
  }
]
</script>

<template>
  <ul class="contract" aria-label="导出契约">
    <li v-for="item in contract" :key="item.label" class="contract__item">
      <strong class="contract__value">{{ item.value }}</strong>
      <span class="contract__label">{{ item.label }}</span>
      <p class="contract__note">{{ item.note }}</p>
    </li>
  </ul>
</template>

<style scoped>
.contract {
  display: grid;
  gap: var(--space-2);
  grid-template-columns: repeat(auto-fit, minmax(220px, 1fr));
  padding: 0;
  margin: 0 0 var(--space-3);
  list-style: none;
}

.contract__item {
  padding: var(--space-3);
  background: var(--panel-2);
  border-left: 3px solid var(--accent);
  border-radius: var(--radius-sm);
}

.contract__value {
  display: block;
  color: var(--ink-1);
  font-weight: 650;
  font-size: var(--text-section);
  font-variant-numeric: tabular-nums;
}

.contract__label {
  color: var(--ink-2);
  font-weight: 500;
  font-size: var(--text-label);
}

.contract__note {
  margin: var(--space-1) 0 0;
  color: var(--ink-3);
  font-size: var(--text-label-sm);
  line-height: 1.65;
}
</style>
