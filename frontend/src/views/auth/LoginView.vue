<script setup lang="ts">
import { computed, onBeforeUnmount, ref, watch } from 'vue';
import { useRoute, useRouter } from 'vue-router';
import BrandLogo from '@/components/BrandLogo.vue';
import Icon from '@/components/Icon.vue';
import heroImg from '@/assets/images/banner-tcm-wellness.jpg';
import { maskPhone } from '@/utils/format';
import { useConfigStore } from '@/stores/config';
import { useUserStore } from '@/stores/user';
import { sendVerificationCode } from '@/api/auth';
import { errorMessage, ApiError } from '@/api/http';

/**
 * v1.5 只开放「手机号 + 验证码」登录（R11）：未注册手机号首次验证即自动建号。
 * 密码登录无对应接口，入口置灰（§1.3「本期未开通」口径，不弹 toast）。
 * 验证码不经接口下发（§1.10），联调时从 haiwu-user 日志里的 `[DEV-CODE]` 读取。
 */
type Mode = 'code' | 'password';

const route = useRoute();
const router = useRouter();
const user = useUserStore();
const config = useConfigStore();

/** 登录页在 BlankLayout 下，不经过 DefaultLayout 的 `ensureLoaded`，这里自己拉一次（失败退回默认值）。 */
void config.ensureLoaded();
/** 包邮门槛来自 SYS_CONFIG（§8.2），不在文案里写死 199。 */
const freeShippingText = computed(() =>
  config.loaded ? `自营仓满 ${config.freeShippingThreshold} 元包邮` : '自营仓满额包邮'
);

const isRegister = computed(() => route.query.mode === 'register');
const redirect = computed(() => (typeof route.query.redirect === 'string' ? route.query.redirect : '/user'));

const mode = ref<Mode>('code');
const phone = ref('13800136620');
const code = ref('');
const agreed = ref(false);
const sending = ref(false);
const submitting = ref(false);
const seconds = ref(0);
const touched = ref(false);
const formError = ref('');
const hint = ref('');

let ticker: number | null = null;

const phoneOk = computed(() => /^1[3-9]\d{9}$/.test(phone.value));
const codeOk = computed(() => /^\d{6}$/.test(code.value));
const canSubmit = computed(() => phoneOk.value && codeOk.value && !submitting.value);

function fieldError(): string {
  if (!phoneOk.value) return '请填写 11 位手机号，以 1 开头';
  if (!codeOk.value) return '验证码是 6 位数字';
  return '';
}

const activeError = computed(() => (touched.value ? fieldError() : ''));

watch([mode, phone, code], () => {
  formError.value = '';
  if (touched.value && !fieldError()) touched.value = false;
});

onBeforeUnmount(() => {
  if (ticker) window.clearInterval(ticker);
});

function startCountdown(from: number) {
  if (ticker) window.clearInterval(ticker);
  seconds.value = Math.max(1, Math.ceil(from));
  ticker = window.setInterval(() => {
    seconds.value -= 1;
    if (seconds.value <= 0 && ticker) {
      window.clearInterval(ticker);
      ticker = null;
    }
  }, 1000);
}

async function sendCode() {
  hint.value = '';
  formError.value = '';
  if (!phoneOk.value || seconds.value > 0 || sending.value) return;
  sending.value = true;
  try {
    const result = await sendVerificationCode(phone.value);
    hint.value = `验证码已下发至 ${maskPhone(phone.value)}，${result.expiresIn} 秒内有效；联调请查看 haiwu-user 日志的 [DEV-CODE]`;
    startCountdown(result.intervalSeconds);
  } catch (error) {
    // 1004 会带 retryAfterSeconds（§2.6 频控），按剩余秒数禁用按钮，别让用户反复空点
    const retry = error instanceof ApiError ? (error.data as { retryAfterSeconds?: number } | null)?.retryAfterSeconds : 0;
    formError.value = errorMessage(error);
    if (retry && retry > 0) {
      startCountdown(retry);
    }
  } finally {
    sending.value = false;
  }
}

async function submit() {
  touched.value = true;
  formError.value = '';
  if (fieldError()) return;
  if (!agreed.value) {
    formError.value = '请先阅读并勾选用户协议与隐私条款';
    return;
  }
  submitting.value = true;
  try {
    await user.login(phone.value, code.value);
    await router.replace(redirect.value);
  } catch (error) {
    formError.value = errorMessage(error);
  } finally {
    submitting.value = false;
  }
}

function fillExample() {
  phone.value = '13800136620';
  agreed.value = true;
  touched.value = false;
  formError.value = '';
  hint.value = '示例手机号已填入：先点「获取验证码」，再从后端日志取 6 位码';
}

function switchMode(next: Mode) {
  if (next === 'password') {
    formError.value = '密码登录本期未开通，请使用短信验证码';
    return;
  }
  mode.value = next;
  touched.value = false;
}

async function signOut() {
  await user.logout();
  router.replace('/login');
}
</script>

<template>
  <section class="auth">
    <!-- 左侧：品牌与信任信息 -->
    <aside class="pitch">
      <div class="pitch-media">
        <img :src="heroImg" alt="中药材与青瓷茶器摆放在石板台面上" loading="eager" />
        <span class="pitch-scrim"></span>
      </div>
      <div class="pitch-copy">
        <p class="eyebrow"><Icon name="sparkle" :size="13" />海屋筹 · 体质化选品</p>
        <h1>登录后可同步<br />舌象记录与调理方案</h1>
        <ul class="pitch-list">
          <li>
            <Icon name="scan" :size="15" />
            <span>舌象判定与历史趋势，换设备也能接着看</span>
          </li>
          <li>
            <Icon name="shield-check" :size="15" />
            <span>健康数据仅用于选品，不做广告画像</span>
          </li>
          <li>
            <Icon name="truck" :size="15" />
            <span>{{ freeShippingText }}，批次检测报告随单</span>
          </li>
        </ul>
        <p class="pitch-note">演示环境不发送真实短信，验证码打印在 haiwu-user 服务日志里（[DEV-CODE]）。</p>
      </div>
    </aside>

    <!-- 右侧：表单 -->
    <div class="panel">
      <div class="panel-top">
        <RouterLink class="mini-brand" to="/shop">
          <span class="mini-mark"><BrandLogo :size="18" /></span>
          <span>海屋筹</span>
        </RouterLink>
        <RouterLink class="back" to="/shop">
          先逛逛商城
          <Icon name="arrow-right" :size="13" />
        </RouterLink>
      </div>

      <div v-if="user.loggedIn" class="card signed">
        <span class="signed-avatar">{{ user.nickname.charAt(0) }}</span>
        <div class="signed-main">
          <h2>当前已登录</h2>
          <p class="signed-acct num">{{ user.account }} · {{ user.level }} · 积分 <b class="num">{{ user.points }}</b></p>
        </div>
        <div class="signed-act">
          <RouterLink class="btn ghost sm" to="/user">去个人中心</RouterLink>
          <button class="btn ghost sm" type="button" @click="signOut">退出此账号</button>
        </div>
      </div>

      <form class="card form" novalidate @submit.prevent="submit">
        <header class="form-head">
          <h2>{{ isRegister ? '注册新账号' : '登录海屋筹' }}</h2>
          <p class="form-sub">
            {{
              isRegister
                ? '手机号即账号，注册后可随时在个人中心修改'
                : user.loggedIn
                  ? '继续填写将切换到其他账号，当前账号数据保留'
                  : '未注册过的手机号验证后自动创建账号'
            }}
          </p>
        </header>

        <div v-if="!isRegister" class="tabs" role="tablist" aria-label="登录方式">
          <button
            type="button"
            role="tab"
            class="tab"
            :class="{ on: mode === 'code' }"
            :aria-selected="mode === 'code'"
            @click="switchMode('code')"
          >
            <Icon name="chat-circle" :size="14" />短信验证码
          </button>
          <button
            type="button"
            role="tab"
            class="tab"
            :class="{ on: mode === 'password' }"
            :aria-selected="mode === 'password'"
            aria-disabled="true"
            title="密码登录本期未开通"
            @click="switchMode('password')"
          >
            <Icon name="shield-check" :size="14" />密码登录<em class="tab-soon">未开通</em>
          </button>
        </div>

        <div class="fld">
          <label for="lg-phone">手机号</label>
          <div class="tel" :class="{ bad: !!activeError }">
            <span class="tel-pre num">+86</span>
            <input
              id="lg-phone"
              v-model="phone"
              type="tel"
              inputmode="numeric"
              autocomplete="tel-national"
              maxlength="11"
              placeholder="11 位手机号"
              aria-describedby="lg-phone-msg"
              @blur="touched = true"
            />
            <button v-if="phone.length > 3" class="tel-clear" type="button" aria-label="清空手机号" @click="phone = ''">
              <Icon name="x" :size="13" />
            </button>
          </div>
          <p id="lg-phone-msg" class="field-msg" :class="{ err: !!activeError }">
            <template v-if="activeError">{{ activeError }}</template>
            <template v-else>仅用于识别身份，不会发送营销短信</template>
          </p>
        </div>

        <div v-if="mode === 'code' || isRegister" class="fld">
          <label for="lg-code">验证码</label>
          <div class="code" :class="{ bad: touched && !codeOk }">
            <input
              id="lg-code"
              v-model="code"
              type="text"
              inputmode="numeric"
              autocomplete="one-time-code"
              maxlength="6"
              placeholder="6 位数字"
              @blur="touched = true"
            />
            <button
              class="code-btn"
              type="button"
              :disabled="!phoneOk || seconds > 0 || sending"
              @click="sendCode"
            >
              <span v-if="sending" class="dots">发送中</span>
              <span v-else-if="seconds > 0" class="num">{{ seconds }} s</span>
              <span v-else>获取验证码</span>
            </button>
          </div>
          <p class="field-msg" :class="{ err: touched && !codeOk }">
            <template v-if="touched && !codeOk">验证码是 6 位数字</template>
            <template v-else-if="hint">{{ hint }}</template>
            <template v-else>验证码 5 分钟内有效；联调时在后端日志里查看 [DEV-CODE]</template>
          </p>
        </div>

        <label class="agree" :class="{ bad: !!formError }">
          <input v-model="agreed" type="checkbox" class="sr" />
          <span class="box" :class="{ on: agreed }" aria-hidden="true">
            <Icon v-if="agreed" name="check-circle" :size="15" weight="fill" />
          </span>
          <span class="agree-text">我已阅读《用户协议》与《隐私条款》，同意账号信息按隐私条款保存</span>
        </label>
        <p v-if="formError" class="form-error" role="alert">
          <Icon name="warning-circle" :size="14" />{{ formError }}
        </p>

        <button class="btn primary lg block" type="submit" :disabled="!canSubmit">
          <span v-if="submitting" class="dots">正在验证</span>
          <template v-else>
            {{ isRegister ? '注册并进入' : '登录' }}
            <Icon name="arrow-right" :size="15" />
          </template>
        </button>

        <button class="demo" type="button" @click="fillExample">
          <Icon name="seal-check" :size="14" />
          <span>填入示例手机号</span>
        </button>

        <div class="alt">
          <span class="alt-line"></span>
          <em>其他登录方式</em>
          <span class="alt-line"></span>
        </div>
        <div class="alt-row">
          <button class="alt-btn" type="button" aria-disabled="true">
            <span class="alt-ico"><Icon name="scan" :size="17" /></span>
            <span class="alt-name">扫码登录</span>
            <em>演示未开通</em>
          </button>
          <button class="alt-btn" type="button" aria-disabled="true">
            <span class="alt-ico"><Icon name="user-focus" :size="17" /></span>
            <span class="alt-name">刷脸登录</span>
            <em>演示未开通</em>
          </button>
        </div>

        <p class="switch">
          <template v-if="isRegister">
            已有账号？
            <RouterLink to="/login">返回登录</RouterLink>
          </template>
          <template v-else>
            还没有账号？
            <RouterLink to="/login?mode=register">用手机号注册</RouterLink>
          </template>
        </p>
      </form>
    </div>
  </section>
</template>

<style scoped lang="scss">
.auth {
  display: grid;
  grid-template-columns: minmax(0, 1.05fr) minmax(420px, 0.95fr);
  gap: 40px;
  width: 100%;
  max-width: var(--container);
  margin-inline: auto;
  padding: 24px 16px 40px;
  align-items: stretch;
}

/* ---------- 左侧 ---------- */
.pitch {
  position: relative;
  display: flex;
  min-height: 480px;
  border-radius: var(--radius-card);
  overflow: hidden;
  border: 1px solid var(--line);
}

.pitch-media {
  position: absolute;
  inset: 0;

  img {
    width: 100%;
    height: 100%;
    object-fit: cover;
    display: block;
  }
}

.pitch-scrim {
  position: absolute;
  inset: 0;
  background: linear-gradient(150deg, rgba(8, 24, 40, 0.9) 8%, rgba(10, 30, 50, 0.62) 58%, rgba(10, 30, 50, 0.36));
}

.pitch-copy {
  position: relative;
  display: flex;
  flex-direction: column;
  justify-content: flex-end;
  gap: 18px;
  width: 100%;
  padding: 34px;
  color: var(--on-strong);
}

.eyebrow {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  font-size: 12px;
  letter-spacing: 0.08em;
  color: var(--on-strong-mute);

  :deep(svg) {
    color: var(--on-strong-mute);
  }
}

.pitch-copy h1 {
  font-size: 30px;
  line-height: 1.34;
  font-weight: 700;
  letter-spacing: -0.01em;
}

.pitch-list {
  display: grid;
  gap: 10px;

  li {
    display: flex;
    align-items: flex-start;
    gap: 9px;
    font-size: 13px;
    line-height: 1.6;
    color: var(--on-strong-dim);

    :deep(svg) {
      flex: none;
      margin-top: 2px;
      color: var(--on-strong-mute);
    }
  }
}

.pitch-note {
  padding-top: 14px;
  border-top: 1px solid rgba(238, 244, 250, 0.22);
  font-size: 11.5px;
  line-height: 1.7;
  color: var(--on-strong-mute);
}

/* ---------- 右侧 ---------- */
.panel {
  display: grid;
  gap: 16px;
}

.panel-top {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 14px;
}

.mini-brand {
  display: inline-flex;
  align-items: center;
  gap: 8px;
  font-size: 14px;
  font-weight: 700;
  color: var(--ink);
}

.mini-mark {
  display: grid;
  place-items: center;
  width: 26px;
  height: 26px;
  border-radius: var(--radius-sm);
  background: var(--brand);
  color: var(--on-brand);
}

.back {
  display: inline-flex;
  align-items: center;
  gap: 5px;
  font-size: 12.5px;
  color: var(--ink-3);

  &:hover {
    color: var(--brand);
  }
}

.signed {
  display: flex;
  align-items: center;
  gap: 14px;
  padding: 16px 20px;
}

.signed-avatar {
  display: grid;
  place-items: center;
  width: 40px;
  height: 40px;
  flex: none;
  border-radius: var(--radius-pill);
  background: var(--brand-tint);
  color: var(--brand);
  font-size: 17px;
  font-weight: 700;
}

.signed-main {
  min-width: 0;

  h2 {
    font-size: 15px;
    font-weight: 700;
  }
}

.signed-acct {
  margin-top: 2px;
  color: var(--ink-2);
  font-size: 12px;
}

.signed-act {
  display: flex;
  flex: none;
  margin-left: auto;
  gap: 8px;
}

.form {
  display: grid;
  gap: 16px;
  padding: 26px;
}

.form-head {
  h2 {
    font-size: 22px;
    font-weight: 700;
    letter-spacing: -0.01em;
  }
}

.form-sub {
  margin-top: 5px;
  color: var(--ink-3);
  font-size: 12.5px;
}

.tabs {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 4px;
  padding: 4px;
  border-radius: var(--radius-pill);
  background: var(--surface-2);
}

.tab {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  gap: 6px;
  height: 34px;
  border: 0;
  border-radius: var(--radius-pill);
  background: transparent;
  color: var(--ink-2);
  font-size: 13px;
  font-weight: 600;
  cursor: pointer;
  transition: background 0.2s, color 0.2s;

  &.on {
    background: var(--surface);
    color: var(--brand);
    box-shadow: var(--shadow-sm);
  }

  &[aria-disabled='true'] {
    color: var(--ink-3);
    cursor: not-allowed;
  }
}

.tab-soon {
  padding: 1px 5px;
  border-radius: var(--radius-pill);
  background: var(--surface-3);
  color: var(--ink-3);
  font-size: 10px;
  font-style: normal;
  font-weight: 500;
}

.fld {
  display: grid;
  gap: 7px;

  label {
    color: var(--ink-2);
    font-size: 12.5px;
    font-weight: 600;
  }
}

.tel,
.code,
.pwd {
  display: flex;
  align-items: center;
  gap: 8px;
  height: 44px;
  padding: 0 12px;
  border: 1px solid var(--line-2);
  border-radius: var(--radius-md);
  background: var(--surface);
  transition: border-color 0.2s, box-shadow 0.2s;

  &:focus-within {
    border-color: var(--brand);
    box-shadow: 0 0 0 3px var(--brand-tint);
  }

  &.bad {
    border-color: var(--trade);
  }

  input {
    flex: 1;
    min-width: 0;
    height: 100%;
    border: 0;
    background: none;
    color: var(--ink);
    font-size: 15px;

    &::placeholder {
      color: var(--ink-3);
    }

    &:focus-visible {
      outline: none;
    }
  }
}

.tel-pre {
  color: var(--ink-3);
  font-size: 13px;
  padding-right: 8px;
  border-right: 1px solid var(--line);
}

.tel-clear,
.pwd-eye {
  display: grid;
  place-items: center;
  width: 26px;
  height: 26px;
  flex: none;
  border: 0;
  border-radius: var(--radius-pill);
  background: transparent;
  color: var(--ink-3);
  cursor: pointer;

  &:hover {
    color: var(--brand);
    background: var(--brand-tint);
  }
}

.code-btn {
  flex: none;
  height: 32px;
  padding: 0 12px;
  border: 1px solid var(--brand-line);
  border-radius: var(--radius-pill);
  background: var(--brand-tint);
  color: var(--brand);
  font-size: 12.5px;
  font-weight: 600;
  cursor: pointer;
  transition: background 0.2s, color 0.2s;

  &:hover:not(:disabled) {
    background: var(--brand);
    color: var(--on-brand);
  }

  &:disabled {
    border-color: var(--line);
    background: var(--surface-2);
    color: var(--ink-3);
    cursor: not-allowed;
  }
}

.field-msg {
  color: var(--ink-3);
  font-size: 11.5px;
  line-height: 1.6;

  &.err {
    color: var(--trade);
  }
}

.agree {
  display: flex;
  align-items: flex-start;
  gap: 9px;
  cursor: pointer;

  &.bad .agree-text {
    color: var(--trade);
  }
}

.box {
  display: grid;
  place-items: center;
  width: 20px;
  height: 20px;
  flex: none;
  margin-top: 1px;
  border: 1px solid var(--line-2);
  border-radius: var(--radius-sm);
  color: var(--brand);
  transition: color 0.2s, border-color 0.2s, background 0.2s;

  &.on {
    border-color: var(--brand);
    background: var(--brand-tint);
  }
}

.sr {
  position: absolute;
  width: 1px;
  height: 1px;
  overflow: hidden;
  clip-path: inset(50%);

  &:focus-visible + .box {
    outline: 2px solid var(--brand);
    outline-offset: 2px;
  }
}

.agree-text {
  color: var(--ink-2);
  font-size: 12px;
  line-height: 1.6;
}

.form-error {
  display: flex;
  align-items: center;
  gap: 6px;
  color: var(--trade);
  font-size: 12px;
}

.block {
  width: 100%;
}

.dots {
  display: inline-flex;
  align-items: center;
  gap: 4px;

  &::after {
    content: '···';
    animation: blink 1s steps(2, end) infinite;
  }
}

@keyframes blink {
  0%,
  100% {
    opacity: 0.35;
  }

  50% {
    opacity: 1;
  }
}

.demo {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  gap: 6px;
  height: 34px;
  align-self: center;
  justify-self: center;
  padding: 0 12px;
  border: 1px dashed var(--brand-line);
  border-radius: var(--radius-pill);
  background: none;
  color: var(--brand);
  font-size: 12.5px;
  cursor: pointer;

  &:hover {
    background: var(--brand-tint);
  }
}

.alt {
  display: grid;
  grid-template-columns: 1fr auto 1fr;
  align-items: center;
  gap: 12px;

  em {
    color: var(--ink-3);
    font-style: normal;
    font-size: 11.5px;
  }
}

.alt-line {
  height: 1px;
  background: var(--line);
}

.alt-row {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 10px;
}

.alt-btn {
  display: grid;
  justify-items: center;
  gap: 2px;
  padding: 12px;
  border: 1px solid var(--line);
  border-radius: var(--radius-md);
  background: var(--surface-2);
  color: var(--ink-2);
  font-size: 13px;
  font-weight: 600;
  cursor: not-allowed;

  .alt-ico {
    display: grid;
    place-items: center;
    width: 30px;
    height: 30px;
    margin-bottom: 3px;
    border-radius: var(--radius-pill);
    background: var(--surface-3);
    color: var(--ink-3);
  }

  em {
    color: var(--ink-3);
    font-style: normal;
    font-size: 10.5px;
    font-weight: 400;
  }
}

.switch {
  text-align: center;
  color: var(--ink-3);
  font-size: 12px;

  a {
    color: var(--brand);
    font-weight: 600;
  }
}

@media (max-width: 1024px) {
  .auth {
    grid-template-columns: 1fr;
    gap: 24px;
    padding-top: 12px;
  }

  .pitch {
    min-height: 260px;
  }

  .pitch-copy {
    padding: 24px;
    gap: 14px;

    h1 {
      font-size: 23px;
    }

    .pitch-list li:nth-child(n + 3) {
      display: none;
    }
  }

  .panel {
    max-width: 520px;
    width: 100%;
    margin-inline: auto;
  }
}

@media (max-width: 560px) {
  .form,
  .signed {
    padding: 20px 16px;
  }

  .alt-row {
    grid-template-columns: 1fr;
  }
}
</style>
