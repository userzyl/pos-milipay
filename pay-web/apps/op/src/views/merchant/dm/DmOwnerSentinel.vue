<script setup lang="ts">
import { DIRECT_OWNER_SENTINEL, checkOwnerSentinel } from '@/api/dm-admin'

/**
 * 归属标识（哨兵值）区块（`DmStepArchive` 子组件）。
 *
 * 单独成组件的原因是它有一个很强的设计决定：**没有输入框**。
 * 这个值一旦被写成非 0，直连主体就会挂到某服务商名下，结算主体与合规责任错配，
 * 且事后极难发现。可输入就等于可错，所以这里只做只读展示 + 现场校验说明。
 */
const ownerCheck = checkOwnerSentinel(DIRECT_OWNER_SENTINEL)
</script>

<template>
  <section class="owner">
    <div class="field">
      <span>归属服务商标识（固定 0）</span>
      <input :value="DIRECT_OWNER_SENTINEL" readonly aria-readonly="true" />
    </div>
    <p class="owner__note">
      <strong>本值由系统固定为 0，不可修改也不可省略</strong>。
      直连商户不经服务商，任一接口收到非 0 值必须拒绝——
      否则该主体会出现在某服务商的视图里，结算主体与合规责任随之错配。
      本项无输入框，是刻意的：可输入就等于可错。
      <span class="owner__check">
        当前校验：{{ ownerCheck.reason }}；提交时按此值显式申报，不依赖服务端默认。
      </span>
    </p>
  </section>
</template>

<style scoped>
.owner {
  display: flex;
  flex-wrap: wrap;
  gap: var(--space-3);
  align-items: flex-start;
  padding: var(--space-3);
  margin-bottom: var(--space-3);
  background: var(--warn-soft);
  border: 1px solid var(--warn-border);
  border-radius: var(--radius-md);
}

.owner .field {
  flex: 0 0 180px;
}

.owner__note {
  flex: 1 1 320px;
  margin: 0;
  color: var(--ink-2);
  font-size: var(--text-label);
  line-height: 1.7;
}

.owner__check {
  display: block;
  margin-top: 4px;
  color: var(--ink-3);
}
</style>
