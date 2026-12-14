<script setup lang="ts">
import { ref } from 'vue'
import { useRouter } from 'vue-router'
import { formatDate } from '@pos-web/shared'
import { appConfig } from '@/app-config'
import type { TrialStatus } from '@/api/partner-onboard'
import RegisterTrail from './register/RegisterTrail.vue'
import RegisterForm from './register/RegisterForm.vue'
import TrialScopeCard from './register/TrialScopeCard.vue'
import TrialDoneCard from './register/TrialDoneCard.vue'
import { REGISTER_STEPS, TRIAL_RULES } from './register/register-steps'

/**
 * 服务商自助注册（需求 §5.1.1 B 路径，**无需登录**）。
 *
 * 流程：自助注册（手机+邮箱）→ 主体初筛（执照 / 工商核验 / 类目 / 法人证件）
 * → 制裁·PEP 初筛 → 建租户 + 置 TRIAL + 发试用套餐。
 *
 * 页面结构上刻意把「能力边界」放在**表单之前**：注册者要先知道"试用期收不到真钱"，
 * 再决定要不要提交。放到提交之后等于先斩后奏，用户会觉得被隐瞒。
 *
 * 路由 `meta: { requiresAuth: false, layout: 'bare' }`：未登录可用，且不套控制台壳
 * （与登录页一致，参考 `views/LoginPage.vue` 的写法）。
 */
const router = useRouter()

const result = ref<TrialStatus | null>(null)
const failMessage = ref('')
const step = ref<'account' | 'screening' | 'sanction' | 'provision'>('account')

function onDone(status: TrialStatus): void {
  failMessage.value = ''
  // 服务端返回即代表 ①②③④ 四步都过了：初筛与制裁筛查是同步前置，通过才建租户。
  step.value = 'provision'
  result.value = status
}

function onFail(message: string): void {
  failMessage.value = message
}

function registerAnother(): void {
  result.value = null
  failMessage.value = ''
  step.value = 'account'
}

async function goTrial(): Promise<void> {
  await router.push('/partner/trial')
}
</script>

<template>
  <main class="reg-page">
    <header class="reg-page__head">
      <p class="reg-page__eyebrow">服务商自助开通</p>
      <h1 class="reg-page__title">注册成为服务商，先试用再签约</h1>
      <p class="reg-page__lead">
        30 天试用期，当天就能在沙箱跑通第一笔测试支付。
        <strong>试用期不能收真钱</strong>——这条限制的理由写在下方，请先看清再提交。
      </p>
    </header>

    <RegisterTrail v-if="!result" :steps="REGISTER_STEPS" :current="step" />

    <p v-if="failMessage" class="reg-page__error" role="alert">{{ failMessage }}</p>

    <TrialDoneCard v-if="result" :status="result" @go-trial="goTrial" @register-another="registerAnother" />

    <template v-else>
      <TrialScopeCard />

      <section class="reg-page__card">
        <h2 class="reg-page__card-title">填写主体资料</h2>
        <p class="reg-page__card-hint">
          执照信息会与工商登记核验比对；经营范围内决定你能开通哪些类目，填错会被初筛驳回。
        </p>
        <RegisterForm @done="onDone" @fail="onFail" />
      </section>

      <section class="reg-page__card is-plain">
        <h2 class="reg-page__card-title">已经在试用或已签约？</h2>
        <p class="reg-page__card-hint">{{ TRIAL_RULES.duplicate }}</p>
        <p class="reg-page__card-hint">
          若你是被驳回后补件重提，可直接用原主体重新提交；驳回记录不影响本次审核。
        </p>
        <p class="reg-page__card-hint">
          已有账号请
          <RouterLink class="reg-page__link" :to="appConfig.loginPath ?? '/partner/login'">
            直接登录
          </RouterLink>
          。
        </p>
      </section>
    </template>

    <footer class="reg-page__foot">
      <span>提交即表示同意《服务商合作协议》与《数据使用说明》。</span>
      <span v-if="result">到期日 {{ formatDate(result.expire_at) }}</span>
    </footer>
  </main>
</template>

<style scoped>
.reg-page {
  width: 100%;
  max-width: 980px;
  padding: var(--space-6) var(--space-5) var(--space-8);
  margin: 0 auto;
}

.reg-page__head {
  margin-bottom: var(--space-4);
}

.reg-page__eyebrow {
  margin: 0 0 4px;
  color: var(--accent);
  font-weight: 600;
  font-size: var(--text-label);
  letter-spacing: 0.06em;
}

.reg-page__title {
  margin: 0 0 var(--space-2);
  color: var(--ink-1);
  font-weight: 600;
  font-size: var(--text-title);
  letter-spacing: -0.01em;
  line-height: 1.35;
}

.reg-page__lead {
  margin: 0;
  color: var(--ink-3);
  font-size: var(--text-body);
  line-height: 1.75;
}

.reg-page__lead strong {
  color: var(--warn);
}

.reg-page__error {
  padding: 10px 12px;
  margin-bottom: var(--space-3);
  color: var(--down);
  font-size: var(--text-body);
  line-height: 1.7;
  background: var(--down-soft);
  border: 1px solid var(--down-border);
  border-radius: var(--radius-sm);
}

.reg-page__card {
  padding: 16px 18px 18px;
  margin-bottom: var(--space-4);
  background: var(--bg);
  border: 1px solid var(--border);
  border-radius: var(--radius-md);
  box-shadow: var(--shadow-1);
}

.reg-page__card.is-plain {
  box-shadow: none;
  border-style: dashed;
}

.reg-page__card-title {
  margin: 0 0 4px;
  color: var(--ink-1);
  font-weight: 600;
  font-size: var(--text-section);
}

.reg-page__card-hint {
  margin: 0 0 var(--space-2);
  color: var(--ink-3);
  font-size: var(--text-label);
  line-height: 1.7;
}

.reg-page__link {
  color: var(--accent);
  font-weight: 500;
  text-decoration: none;
}

.reg-page__link:hover {
  text-decoration: underline;
}

.reg-page__foot {
  display: flex;
  flex-wrap: wrap;
  gap: var(--space-3);
  justify-content: space-between;
  margin-top: var(--space-4);
  color: var(--ink-4);
  font-size: var(--text-label);
}
</style>
