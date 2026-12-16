<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import type { SaasPlan, SaasPlanRequest } from '@/api/saas'
import { appConfig } from '@/app-config'
import { fetchMenuTree, type MenuEnd, type MenuNode } from '@/api/menu-config'

/**
 * 套餐配置表单（含「菜单权限」树）。
 *
 * 菜单权限用于配置该套餐可开放给租户/商户使用的菜单范围（对齐 yudao 套餐编辑里的菜单勾选树）：
 *   - 勾选子节点自动带上祖先；取消父节点自动清空后代；
 *   - 支持「全选 / 全不选」与「全部展开 / 折叠」；
 *   - 保存为逗号分隔的菜单编码，空值表示不限制（由后端/角色授权继续做减法）。
 */
const props = withDefaults(
  defineProps<{
    initial?: SaasPlan | null
    saving?: boolean
  }>(),
  {
    initial: null,
    saving: false
  }
)

const emit = defineEmits<{
  submit: [payload: SaasPlanRequest]
  cancel: []
}>()

const ENDS: readonly { key: MenuEnd; label: string }[] = [
  { key: 'op', label: '平台运营' },
  { key: 'sp', label: '服务商' },
  { key: 'mch', label: '商户' },
  { key: 'dm', label: '直连商户' }
]

function parseCodes(raw: string | null | undefined): string[] {
  if (!raw) return []
  const text = raw.trim()
  if (!text) return []
  try {
    const parsed: unknown = JSON.parse(text)
    if (Array.isArray(parsed)) return parsed.map((item) => String(item))
  } catch {
    /* 非 JSON：按逗号分隔处理 */
  }
  return text
    .split(',')
    .map((item) => item.trim())
    .filter(Boolean)
}

const initial = props.initial
const form = reactive({
  plan_no: initial?.plan_no ?? '',
  plan_name: initial?.plan_name ?? '',
  tier: initial?.tier ?? '',
  quota_txn: initial?.quota_txn === undefined ? '' : String(initial.quota_txn),
  quota_mch: initial?.quota_mch === undefined ? '' : String(initial.quota_mch),
  quota_source:
    initial?.quota_source === null || initial?.quota_source === undefined
      ? ''
      : String(initial.quota_source),
  feature_json: initial?.feature_json ?? '',
  sla_level: initial?.sla_level ?? '',
  support_level: initial?.support_level ?? '',
  price: initial?.price === undefined ? '' : String(initial.price),
  status: initial?.status ?? 'ACTIVE'
})
const localError = ref('')

/* ── 菜单权限树 ─────────────────────────────────────────── */
interface FlatMenuRow {
  readonly code: string
  readonly parentCode: string | null
  readonly title: string
  readonly depth: number
  readonly endLabel: string
  readonly childCodes: readonly string[]
}

const menuRows = ref<readonly FlatMenuRow[]>([])
const menuLoading = ref(false)
const menuError = ref('')
const checkedCodes = ref<string[]>(parseCodes(initial?.menu_codes))
const expanded = ref(true)

function flatten(nodes: readonly MenuNode[], endLabel: string, depth = 0, out: FlatMenuRow[] = []): FlatMenuRow[] {
  for (const node of nodes) {
    out.push({
      code: node.menu_code,
      parentCode: node.parent_code ?? null,
      title: node.title,
      depth,
      endLabel,
      childCodes: (node.children ?? []).map((child) => child.menu_code)
    })
    flatten(node.children ?? [], endLabel, depth + 1, out)
  }
  return out
}

async function loadMenus(): Promise<void> {
  menuLoading.value = true
  menuError.value = ''
  try {
    const lists = await Promise.all(
      ENDS.map(async (end) => ({ end, nodes: await fetchMenuTree(end.key) }))
    )
    const rows: FlatMenuRow[] = []
    for (const item of lists) {
      flatten(item.nodes, item.end.label, 0, rows)
    }
    menuRows.value = rows
  } catch (caught) {
    // 本地演示（fixtures 未提供菜单接口）回退为页面配置中的运营端菜单结构，保证表单可用。
    const rows: FlatMenuRow[] = []
    const walk = (
      items: readonly { key: string; label: string; children?: readonly unknown[] }[],
      parentCode: string | null,
      depth: number
    ): void => {
      for (const item of items) {
        const children = (item.children ?? []) as readonly {
          key: string
          label: string
          children?: readonly unknown[]
        }[]
        rows.push({
          code: item.key,
          parentCode,
          title: item.label,
          depth,
          endLabel: '平台运营',
          childCodes: children.map((child) => child.key)
        })
        walk(children, item.key, depth + 1)
      }
    }
    for (const section of appConfig.menu) {
      if (section.single) {
        const only = section.items[0]
        if (only) {
          rows.push({
            code: only.key,
            parentCode: null,
            title: section.label,
            depth: 0,
            endLabel: '平台运营',
            childCodes: []
          })
        }
        continue
      }
      rows.push({
        code: section.key,
        parentCode: null,
        title: section.label,
        depth: 0,
        endLabel: '平台运营',
        childCodes: section.items.map((item) => item.key)
      })
      walk(section.items as unknown as readonly { key: string; label: string; children?: readonly unknown[] }[], section.key, 1)
    }
    menuRows.value = rows
    menuError.value = rows.length > 0 ? '' : caught instanceof Error ? caught.message : '菜单加载失败'
  } finally {
    menuLoading.value = false
  }
}

onMounted(() => {
  void loadMenus()
})

const visibleMenuRows = computed(() =>
  expanded.value ? menuRows.value : menuRows.value.filter((row) => row.depth === 0)
)

const allChecked = computed(
  () => menuRows.value.length > 0 && menuRows.value.every((row) => checkedCodes.value.includes(row.code))
)

function toggleAll(checked: boolean): void {
  checkedCodes.value = checked ? menuRows.value.map((row) => row.code) : []
}

function toggleRow(code: string): void {
  const byCode = new Map(menuRows.value.map((row) => [row.code, row]))
  const next = new Set(checkedCodes.value)
  const row = byCode.get(code)
  if (!row) return
  if (next.has(code)) {
    // 取消父级：清空自身与全部后代（子级不能脱离父级单独存在）。
    next.delete(code)
    const stack = [...row.childCodes]
    while (stack.length > 0) {
      const child = stack.pop()
      if (!child) continue
      next.delete(child)
      stack.push(...(byCode.get(child)?.childCodes ?? []))
    }
  } else {
    // 勾选父级：自动勾选全部后代；勾选子级时自动补齐祖先。
    next.add(code)
    const stack = [...row.childCodes]
    while (stack.length > 0) {
      const child = stack.pop()
      if (!child) continue
      next.add(child)
      stack.push(...(byCode.get(child)?.childCodes ?? []))
    }
    let parent = row.parentCode
    while (parent) {
      next.add(parent)
      parent = byCode.get(parent)?.parentCode ?? null
    }
  }
  checkedCodes.value = [...next]
}

function intValue(value: string): number {
  return Number(value)
}

function onSubmit(): void {
  localError.value = ''
  const quotaTxn = intValue(form.quota_txn)
  const quotaMch = intValue(form.quota_mch)
  const quotaSource = form.quota_source.trim() ? intValue(form.quota_source) : null
  const price = intValue(form.price)
  if (!form.plan_no.trim() || !form.plan_name.trim() || !form.tier.trim()) {
    localError.value = '套餐号、名称、档位必填'
    return
  }
  if (
    !Number.isSafeInteger(quotaTxn) ||
    !Number.isSafeInteger(quotaMch) ||
    (quotaSource !== null && !Number.isSafeInteger(quotaSource)) ||
    !Number.isSafeInteger(price)
  ) {
    localError.value = '额度与价格必须是整数（价格单位为分）'
    return
  }
  emit('submit', {
    id: initial?.id,
    plan_no: form.plan_no.trim(),
    plan_name: form.plan_name.trim(),
    tier: form.tier.trim(),
    quota_txn: quotaTxn,
    quota_mch: quotaMch,
    quota_source: quotaSource,
    feature_json: form.feature_json.trim() || null,
    menu_codes: checkedCodes.value.length > 0 ? checkedCodes.value.join(',') : null,
    sla_level: form.sla_level.trim(),
    support_level: form.support_level.trim(),
    price,
    status: form.status
  })
}
</script>

<template>
  <form class="plan-form" @submit.prevent="onSubmit">
    <p v-if="localError" class="plan-form__error" role="alert">{{ localError }}</p>
    <div class="plan-form__grid">
      <label class="field"><span>套餐号</span><input v-model="form.plan_no" /></label>
      <label class="field"><span>名称</span><input v-model="form.plan_name" /></label>
      <label class="field"><span>档位</span><input v-model="form.tier" /></label>
      <label class="field"
        ><span>月笔数额度</span><input v-model="form.quota_txn" inputmode="numeric"
      /></label>
      <label class="field"
        ><span>商户数上限</span><input v-model="form.quota_mch" inputmode="numeric"
      /></label>
      <label class="field"
        ><span>号源数上限</span><input v-model="form.quota_source" inputmode="numeric"
      /></label>
      <label class="field"><span>SLA 档</span><input v-model="form.sla_level" /></label>
      <label class="field"><span>支持档</span><input v-model="form.support_level" /></label>
      <label class="field"
        ><span>价格（分/月）</span><input v-model="form.price" inputmode="numeric"
      /></label>
      <label class="field">
        <span>状态</span>
        <select v-model="form.status">
          <option value="ACTIVE">启用</option>
          <option value="RETIRED">已退役</option>
        </select>
      </label>
    </div>

    <!-- 菜单权限：配置该套餐可开放给租户使用的菜单范围 -->
    <div class="plan-menu">
      <div class="plan-menu__head">
        <span class="plan-menu__title">菜单权限</span>
        <div class="plan-menu__tools">
          <label class="plan-menu__check">
            <input
              type="checkbox"
              :checked="allChecked"
              @change="toggleAll(($event.target as HTMLInputElement).checked)"
            />
            全选 / 全不选
          </label>
          <button type="button" class="plan-menu__btn" @click="expanded = !expanded">
            {{ expanded ? '全部折叠' : '全部展开' }}
          </button>
        </div>
      </div>
      <p v-if="menuLoading" class="plan-menu__hint">正在加载菜单…</p>
      <p v-else-if="menuError" class="plan-menu__error" role="alert">{{ menuError }}</p>
      <p v-else-if="menuRows.length === 0" class="plan-menu__hint">暂无可配置的菜单。</p>
      <ul v-else class="plan-menu__list" aria-label="套餐菜单权限">
        <li
          v-for="row in visibleMenuRows"
          :key="row.code"
          class="plan-menu__row"
          :style="{ paddingLeft: `${row.depth * 18}px` }"
        >
          <label class="plan-menu__row-label">
            <input
              type="checkbox"
              :checked="checkedCodes.includes(row.code)"
              @change="toggleRow(row.code)"
            />
            <span>{{ row.title }}</span>
            <em class="plan-menu__end">{{ row.endLabel }}</em>
          </label>
        </li>
      </ul>
      <p class="plan-menu__summary">
        已选 {{ checkedCodes.length }} / {{ menuRows.length }} 项菜单；不勾选表示不限制（由角色授权继续做减法）。
      </p>
    </div>

    <label class="field"
      ><span>功能开关 JSON</span><textarea v-model="form.feature_json" rows="3" />
    </label>
    <div class="plan-form__actions">
      <button type="button" class="button-ghost" :disabled="saving" @click="emit('cancel')">
        取消
      </button>
      <button type="submit" class="primary-button" :disabled="saving">
        {{ saving ? '保存中' : '保存' }}
      </button>
    </div>
  </form>
</template>

<style scoped>
.plan-form {
  padding: 0;
  margin: 0;
  background: transparent;
  border: 0;
}

.plan-form__header {
  display: flex;
  justify-content: space-between;
  align-items: center;
  margin-bottom: 12px;
}

.plan-form__header h3 {
  margin: 0;
  font-size: 16px;
}

.plan-form__grid {
  display: grid;
  gap: 12px;
  grid-template-columns: repeat(auto-fill, minmax(200px, 1fr));
  margin-bottom: 12px;
}

.field {
  display: flex;
  flex-direction: column;
  gap: 4px;
  margin-bottom: 12px;
  color: var(--ink-3);
  font-size: 13px;
}

.field input,
.field select,
.field textarea {
  padding: 6px 8px;
  color: var(--ink-1);
  font-family: inherit;
  font-size: 13px;
  background: var(--surface-1);
  border: 1px solid var(--border-strong);
  border-radius: var(--radius-sm);
}

.plan-menu {
  padding: 12px 14px;
  margin-bottom: 12px;
  background: var(--surface-2);
  border: 1px solid var(--border);
  border-radius: var(--radius-lg);
}

.plan-menu__head {
  display: flex;
  flex-wrap: wrap;
  gap: 8px 16px;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 8px;
}

.plan-menu__title {
  color: var(--ink-1);
  font-weight: 600;
  font-size: var(--text-section);
}

.plan-menu__tools {
  display: flex;
  gap: 12px;
  align-items: center;
  font-size: 12px;
}

.plan-menu__check {
  display: inline-flex;
  gap: 6px;
  align-items: center;
  color: var(--ink-2);
}

.plan-menu__btn {
  height: 28px;
  padding: 0 10px;
  color: var(--ink-2);
  font-family: inherit;
  font-size: 12px;
  background: var(--surface-1);
  border: 1px solid var(--border-strong);
  border-radius: var(--radius-sm);
  cursor: pointer;
}

.plan-menu__list {
  max-height: 240px;
  padding: 6px;
  margin: 0;
  overflow-y: auto;
  list-style: none;
  background: var(--surface-1);
  border: 1px solid var(--border);
  border-radius: var(--radius-md);
}

.plan-menu__row {
  padding: 3px 4px;
}

.plan-menu__row-label {
  display: flex;
  gap: 8px;
  align-items: center;
  color: var(--ink-2);
  font-size: 13px;
  cursor: pointer;
}

.plan-menu__end {
  color: var(--ink-4);
  font-style: normal;
  font-size: 11px;
}

.plan-menu__hint,
.plan-menu__summary {
  margin: 6px 0 0;
  color: var(--ink-3);
  font-size: 12px;
}

.plan-menu__error {
  margin: 6px 0 0;
  color: var(--down);
  font-size: 12px;
}

.plan-form__error {
  padding: 8px 12px;
  margin: 0 0 12px;
  color: var(--down);
  background: var(--down-soft);
  border: 1px solid var(--down-border);
  border-radius: var(--radius-sm);
}

.plan-form__actions {
  display: flex;
  gap: 8px;
  justify-content: flex-end;
}

.primary-button {
  height: 34px;
  padding: 0 16px;
  color: var(--on-accent);
  font-family: inherit;
  font-weight: 600;
  background-color: var(--accent);
  background-image: var(--accent-gradient);
  border: 0;
  border-radius: var(--radius-sm);
  cursor: pointer;
}

.button-ghost {
  height: 34px;
  padding: 0 14px;
  color: var(--ink-2);
  font-family: inherit;
  font-size: 13px;
  background: var(--surface-1);
  border: 1px solid var(--border-strong);
  border-radius: var(--radius-sm);
  cursor: pointer;
}
</style>
