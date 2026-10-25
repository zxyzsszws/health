<script setup lang="ts">
/**
 * 全站布局。
 *
 * <p>层级从 5 层压到 3 层：masthead（品牌 / 搜索 / 购物车 / 头像菜单）→ 主导航
 * （商城 / 健康 / 社区）→ 页脚。原来的 utility 条把「你好、会员等级、我的订单、
 * 养生社区、深色」和主导航重复了一遍，热搜条又把 4 个搜索词摊在页面顶部，两者都删除。
 *
 * <p>账户类入口（个人中心 / 我的订单 / 我的收藏 / 地址 / 退出）收进右上角头像下拉，
 * 主导航只留三个业务域，这是「找不到功能」的主要解法。
 */
import { computed, onBeforeUnmount, onMounted, ref, watch } from 'vue';
import { useRoute, useRouter } from 'vue-router';
import Icon from '@/components/Icon.vue';
import BrandLogo from '@/components/BrandLogo.vue';
import ConfirmHost from '@/components/ConfirmHost.vue';
import { useCartStore } from '@/stores/cart';
import { useConfigStore } from '@/stores/config';
import { useUserStore } from '@/stores/user';
import { confirmAction } from '@/composables/useConfirm';

const route = useRoute();
const router = useRouter();
const cart = useCartStore();
const config = useConfigStore();
const user = useUserStore();

const hotWords = ['陈皮普洱', '电子血压计', '艾草足浴包', '灵芝孢子粉', '体脂秤'];
const keyword = ref('');
const suggestOpen = ref(false);
const navStuck = ref(false);
const mobileMenuOpen = ref(false);
const accountOpen = ref(false);
const accountWrap = ref<HTMLElement | null>(null);
const accountBtn = ref<HTMLButtonElement | null>(null);

const sentinel = ref<HTMLElement | null>(null);
let observer: IntersectionObserver | null = null;

/** 主导航只有三个业务域；购物车是图标，账户在头像菜单。 */
const navs = [
  { label: '商城', to: '/shop', nav: 'shop' },
  { label: '健康', to: '/health', nav: 'health' },
  { label: '社区', to: '/community', nav: 'community' },
];

/** 账户下拉：只放真正有页面的入口，未开通能力不出现在这里。 */
const accountLinks = [
  { label: '个人中心', icon: 'user-circle', to: '/user' },
  { label: '我的订单', icon: 'package', to: '/user/orders' },
  { label: '我的收藏', icon: 'star', to: '/user/favorites' },
  { label: '收货地址', icon: 'map-pin', to: '/user/addresses' },
  { label: '会员资料', icon: 'file-text', to: '/user/profile' },
];

const activeNav = computed(() => (route.meta.nav as string) || 'shop');

/**
 * 页脚包邮文案的唯一来源是 `SYS_CONFIG.freeShippingThreshold`（§8.2，前端不得写死 199）。
 * 配置还没回来时不编一个数字，退成「满额包邮」——宁可文案模糊，也不要显示一个错的金额。
 */
const freeShippingText = computed(() =>
  config.loaded ? `满 ${config.freeShippingThreshold} 元包邮` : '满额包邮'
);

function submitSearch(word?: string) {
  keyword.value = word ?? keyword.value;
  suggestOpen.value = false;
  router.push({ path: '/shop/list', query: keyword.value ? { q: keyword.value } : {} });
}

function closeMobile() {
  mobileMenuOpen.value = false;
}

function onDocumentClick(event: MouseEvent) {
  if (!accountOpen.value) return;
  if (accountWrap.value?.contains(event.target as Node)) return;
  accountOpen.value = false;
}

/** 头像下拉是普通 popover，不走 AppModal 的弹窗栈，Esc 需要单独处理。 */
function onDocumentKeydown(event: KeyboardEvent) {
  if (event.key !== 'Escape') return;
  if (mobileMenuOpen.value) {
    mobileMenuOpen.value = false;
    return;
  }
  if (!accountOpen.value) return;
  accountOpen.value = false;
  accountBtn.value?.focus();
}

/** 移动端抽屉盖住整屏，展开时锁住 body 滚动，收起/换页时复原。 */
watch(mobileMenuOpen, (open) => {
  document.body.style.overflow = open ? 'hidden' : '';
});

async function logout() {
  accountOpen.value = false;
  const ok = await confirmAction({
    title: '退出登录？',
    body: '退出后需要重新验证手机号才能查看账号数据。',
    confirmText: '退出登录',
  });
  if (!ok) return;
  await user.logout();
  cart.reset();
  router.push('/shop');
}

watch(() => route.fullPath, () => {
  closeMobile();
  accountOpen.value = false;
});

onMounted(() => {
  // SYS_CONFIG 全站可见（页脚包邮文案、购物车门槛），进站先拉一次
  void config.ensureLoaded();
  document.addEventListener('click', onDocumentClick);
  document.addEventListener('keydown', onDocumentKeydown);
  if (!sentinel.value) return;
  observer = new IntersectionObserver(([entry]) => (navStuck.value = !entry.isIntersecting), {
    threshold: 0,
  });
  observer.observe(sentinel.value);
});

onBeforeUnmount(() => {
  observer?.disconnect();
  document.removeEventListener('click', onDocumentClick);
  document.removeEventListener('keydown', onDocumentKeydown);
  if (mobileMenuOpen.value) document.body.style.overflow = '';
});
</script>

<template>
  <div class="shell">
    <header class="masthead">
      <div class="container masthead-inner">
        <RouterLink to="/shop" class="brand">
          <span class="brand-mark"><BrandLogo :size="26" /></span>
          <span class="brand-text">
            <strong>海屋筹</strong>
            <em>HAIWU CHOU</em>
          </span>
        </RouterLink>

        <div class="search">
          <div class="search-box" :class="{ focused: suggestOpen }">
            <input
              v-model="keyword"
              type="search"
              placeholder="搜索商品名称、品牌或关键词"
              aria-label="搜索商品"
              @focus="suggestOpen = true"
              @keyup.enter="submitSearch()"
            />
            <button class="btn primary search-go" type="button" @click="submitSearch()">
              <Icon name="magnifying-glass" :size="16" />
              <span>搜索</span>
            </button>
          </div>
          <ul v-if="suggestOpen" class="suggest">
            <li class="suggest-title">大家在搜</li>
            <li v-for="word in hotWords" :key="word">
              <button type="button" @mousedown.prevent="submitSearch(word)">
                <Icon name="trend-up" :size="14" />
                <span>{{ word }}</span>
              </button>
            </li>
          </ul>
        </div>

        <div class="masthead-actions">
          <button class="theme-btn" type="button" :aria-label="user.theme === 'dark' ? '切换浅色' : '切换深色'" @click="user.toggleTheme()">
            <Icon :name="user.theme === 'dark' ? 'sun' : 'sun-dim'" :size="17" />
          </button>

          <RouterLink to="/cart" class="cart-btn" aria-label="购物车">
            <Icon name="cart-simple" :size="20" />
            <b v-if="cart.count" class="cart-badge num">{{ cart.count }}</b>
          </RouterLink>

          <div ref="accountWrap" class="account-wrap">
            <button
              ref="accountBtn"
              class="account-btn"
              type="button"
              :aria-expanded="accountOpen"
              aria-haspopup="menu"
              @click="accountOpen = !accountOpen"
            >
              <span class="avatar">
                <img
                  v-if="user.profile?.avatarUrl"
                  :src="user.profile.avatarUrl"
                  alt=""
                  style="width: 100%; height: 100%; object-fit: cover; border-radius: inherit"
                />
                <template v-else>{{ user.loggedIn ? user.nickname.slice(0, 1) : '?' }}</template>
              </span>
              <span class="account-text">
                <strong>{{ user.loggedIn ? user.nickname : '登录 / 注册' }}</strong>
                <em v-if="user.loggedIn" class="num">{{ user.points }} 积分</em>
                <em v-else>点此登录</em>
              </span>
              <Icon name="caret-down" :size="12" class="caret" />
            </button>

            <Transition name="menu">
              <div v-if="accountOpen" class="account-menu" role="menu">
                <template v-if="user.loggedIn">
                  <p class="menu-head">
                    <span class="menu-name">{{ user.nickname }}</span>
                    <span class="menu-sub">{{ user.level }} · <b class="num">{{ user.points }}</b> 积分</span>
                  </p>
                  <RouterLink
                    v-for="link in accountLinks"
                    :key="link.to"
                    :to="link.to"
                    class="menu-row"
                    role="menuitem"
                  >
                    <Icon :name="link.icon" :size="15" />
                    <span>{{ link.label }}</span>
                  </RouterLink>
                  <div class="menu-sep"></div>
                  <button class="menu-row danger" type="button" role="menuitem" @click="logout">
                    <Icon name="x" :size="15" />
                    <span>退出登录</span>
                  </button>
                </template>
                <template v-else>
                  <RouterLink to="/login" class="menu-row" role="menuitem">
                    <Icon name="user-circle" :size="15" /><span>登录</span>
                  </RouterLink>
                  <RouterLink to="/login?mode=register" class="menu-row" role="menuitem">
                    <Icon name="sparkle" :size="15" /><span>注册新账号</span>
                  </RouterLink>
                  <div class="menu-sep"></div>
                  <RouterLink to="/shop/list" class="menu-row" role="menuitem">
                    <Icon name="grid" :size="15" /><span>浏览全部商品</span>
                  </RouterLink>
                </template>
              </div>
            </Transition>
          </div>
        </div>

        <button
          class="hamburger icon-btn"
          type="button"
          :aria-label="mobileMenuOpen ? '关闭菜单' : '打开菜单'"
          @click="mobileMenuOpen = !mobileMenuOpen"
        >
          <Icon :name="mobileMenuOpen ? 'x' : 'grid'" :size="18" />
        </button>
      </div>
    </header>

    <div ref="sentinel" class="sentinel"></div>
    <nav class="mainnav" :class="{ stuck: navStuck }" aria-label="主导航">
      <div class="container mainnav-inner">
        <RouterLink
          v-for="item in navs"
          :key="item.to"
          :to="item.to"
          class="nav-item"
          :class="{ on: activeNav === item.nav }"
        >
          {{ item.label }}
        </RouterLink>
        <RouterLink to="/shop/list" class="nav-sub" :class="{ on: activeNav === 'list' }">
          <Icon name="grid" :size="14" />
          <span>全部分类</span>
        </RouterLink>
        <RouterLink to="/health/assessment" class="nav-promo">
          <Icon name="scan" :size="15" />
          <span>体质自评</span>
        </RouterLink>
      </div>
    </nav>

    <Transition name="sheet">
      <div v-if="mobileMenuOpen" class="mobile-sheet">
        <RouterLink v-for="item in navs" :key="item.to" :to="item.to">{{ item.label }}</RouterLink>
        <RouterLink to="/shop/list">全部分类</RouterLink>
        <RouterLink to="/cart">购物车<span v-if="cart.count" class="num">{{ cart.count }}</span></RouterLink>
        <RouterLink :to="user.loggedIn ? '/user' : '/login'">
          {{ user.loggedIn ? '个人中心' : '登录 / 注册' }}
        </RouterLink>
      </div>
    </Transition>

    <main class="page"><RouterView /></main>

    <footer class="site-foot">
      <div class="container">
        <ul class="assure">
          <li><Icon name="shield-check" :size="20" /><span><strong>商品信息</strong>以服务端数据为准</span></li>
          <li><Icon name="truck" :size="20" /><span><strong>{{ freeShippingText }}</strong>运费以结算预览为准</span></li>
          <li><Icon name="arrows-clockwise" :size="20" /><span><strong>开发联调</strong>模拟支付，不真实扣款</span></li>
          <li><Icon name="first-aid" :size="20" /><span><strong>个人档案</strong>登录后仅查看本人记录</span></li>
        </ul>
        <div class="foot-cols">
          <div class="foot-brand">
            <span class="brand-mark"><BrandLogo :size="24" /></span>
            <p>海屋筹</p>
            <small>把体质自评、日常记录与选购放在同一处。<br />不提供医疗诊断，在线客服尚未开放。</small>
          </div>
          <div class="foot-links">
            <section>
              <h4>选购</h4>
              <RouterLink to="/shop/list?cat=1">养生茶饮</RouterLink><RouterLink to="/shop/list?cat=4">滋补膏粉</RouterLink><RouterLink to="/shop/list?cat=3">艾灸理疗</RouterLink><RouterLink to="/shop/list?cat=5">家庭监测</RouterLink>
            </section>
            <section>
              <h4>健康</h4>
              <RouterLink to="/health">健康概览</RouterLink><RouterLink to="/health/profile">健康档案</RouterLink><RouterLink to="/health/vitals">体征记录</RouterLink><RouterLink to="/health/plan">调理方案</RouterLink>
            </section>
            <section>
              <h4>帮助</h4>
              <RouterLink to="/user/orders">订单与发票信息</RouterLink><RouterLink to="/user/addresses">收货地址</RouterLink><span>退换货（未开放）</span><span>企业采购（未开放）</span>
            </section>
            <section>
              <h4>关于</h4>
              <span>本地开发联调环境</span><span>商品由种子数据提供</span><span>真实短信尚未接入</span><span>不提供医疗建议</span>
            </section>
          </div>
        </div>
        <p class="foot-legal">
          当前页面连接真实后端；账号、订单、健康记录与社区内容会持久化。商品素材为本地示例图，支付为模拟渠道，不提供医疗建议。
        </p>
      </div>
    </footer>

    <Transition name="toast">
      <div v-if="cart.toast" class="toast">
        <Icon name="check-circle" :size="17" />
        <span>{{ cart.toast }}</span>
        <RouterLink to="/cart" @click="cart.toast = ''">去购物车</RouterLink>
      </div>
    </Transition>

    <ConfirmHost />
  </div>
</template>

<style scoped lang="scss">
.shell {
  display: flex;
  flex-direction: column;
  min-height: 100dvh;
}

/* masthead
   层序：sticky 主导航 40 < masthead 60 < 购物车抽屉 80/90 < 弹窗 200 */
.masthead {
  position: relative;
  z-index: 60;
  background: var(--surface);
  border-bottom: 1px solid var(--line);
}

.masthead-inner {
  display: grid;
  grid-template-columns: auto minmax(240px, 1fr) auto;
  align-items: center;
  gap: 24px;
  height: 68px;
}

.brand {
  display: flex;
  align-items: center;
  gap: 10px;
}

.brand-mark {
  display: grid;
  place-items: center;
  width: 38px;
  height: 38px;
  border-radius: var(--radius-md);
  background: var(--brand);
  color: var(--on-brand);
  box-shadow: var(--shadow-sm);
}

.brand-text {
  display: grid;
  line-height: 1.1;

  strong {
    font-size: 18px;
    letter-spacing: 0.02em;
  }

  em {
    font-style: normal;
    font-size: 10px;
    letter-spacing: 0.16em;
    color: var(--ink-3);
  }
}

.search {
  position: relative;
  max-width: 600px;
  width: 100%;
}

.search-box {
  display: flex;
  align-items: center;
  height: 42px;
  padding: 3px 3px 3px 16px;
  border: 1.5px solid var(--brand);
  border-radius: var(--radius-pill);
  background: var(--surface);
  transition: box-shadow 0.2s;

  &.focused,
  &:focus-within {
    box-shadow: 0 0 0 4px var(--brand-tint);
  }

  input {
    flex: 1;
    min-width: 0;
    border: 0;
    background: none;
    font-size: 14px;
    // 焦点提示由外层胶囊的 box-shadow 承担，输入框自身不再画圈
    outline: none;

    &::placeholder {
      color: var(--ink-3);
    }
  }

  .search-go {
    height: 34px;
    padding: 0 18px;
  }
}

.suggest {
  position: absolute;
  top: calc(100% + 6px);
  left: 0;
  right: 0;
  z-index: 30;
  padding: 6px;
  border: 1px solid var(--line);
  border-radius: var(--radius-md);
  background: var(--surface);
  box-shadow: var(--shadow-md);

  .suggest-title {
    padding: 6px 12px 4px;
    color: var(--ink-3);
    font-size: 12px;
  }

  button {
    display: flex;
    align-items: center;
    gap: 8px;
    width: 100%;
    padding: 7px 12px;
    border: 0;
    border-radius: var(--radius-sm);
    background: none;
    text-align: left;
    cursor: pointer;

    :deep(svg) {
      color: var(--brand);
    }

    &:hover {
      background: var(--brand-tint);
    }
  }
}

.masthead-actions {
  display: flex;
  align-items: center;
  gap: 8px;
}

.theme-btn {
  display: grid;
  place-items: center;
  width: 36px;
  height: 36px;
  border: 1px solid var(--line);
  border-radius: var(--radius-pill);
  background: var(--surface);
  color: var(--ink-2);
  cursor: pointer;

  &:hover {
    border-color: var(--brand-line);
    color: var(--brand);
    background: var(--brand-tint);
  }
}

.cart-btn {
  position: relative;
  display: grid;
  place-items: center;
  width: 40px;
  height: 40px;
  border: 1px solid var(--line-2);
  border-radius: var(--radius-pill);
  background: var(--surface-2);
  color: var(--ink);
  transition: border-color 0.2s, color 0.2s, transform 0.18s var(--ease);

  &:hover {
    border-color: var(--brand);
    color: var(--brand);
  }

  &:active {
    transform: scale(0.97);
  }
}

.cart-badge {
  position: absolute;
  top: -5px;
  right: -5px;
  min-width: 18px;
  height: 18px;
  padding: 0 5px;
  border-radius: var(--radius-pill);
  background: var(--trade);
  color: var(--on-strong);
  font-size: 11px;
  line-height: 18px;
  text-align: center;
}

/* ---------- 头像菜单 ---------- */
.account-wrap {
  position: relative;
}

.account-btn {
  display: flex;
  align-items: center;
  gap: 8px;
  padding: 3px 8px 3px 3px;
  border: 1px solid transparent;
  border-radius: var(--radius-pill);
  background: transparent;
  cursor: pointer;
  transition: border-color 0.2s, background 0.2s;

  &:hover,
  &[aria-expanded='true'] {
    border-color: var(--line-2);
    background: var(--surface-2);
  }

  .avatar {
    display: grid;
    place-items: center;
    flex: none;
    width: 34px;
    height: 34px;
    border-radius: var(--radius-pill);
    background: var(--brand-tint);
    border: 1px solid var(--brand-line);
    color: var(--brand);
    font-weight: 700;
  }

  .account-text {
    display: grid;
    justify-items: start;
    line-height: 1.25;
    max-width: 110px;

    strong {
      overflow: hidden;
      max-width: 100%;
      font-size: 13px;
      font-weight: 600;
      text-overflow: ellipsis;
      white-space: nowrap;
    }

    em {
      font-style: normal;
      color: var(--ink-3);
      font-size: 11px;
    }
  }

  .caret {
    color: var(--ink-3);
  }
}

.account-menu {
  position: absolute;
  top: calc(100% + 8px);
  right: 0;
  z-index: 70;
  width: 216px;
  padding: 6px;
  border: 1px solid var(--line);
  border-radius: var(--radius-md);
  background: var(--surface);
  box-shadow: var(--shadow-md);
}

.menu-head {
  display: grid;
  gap: 2px;
  padding: 8px 10px 10px;
  border-bottom: 1px solid var(--line);
  margin-bottom: 4px;

  .menu-name {
    font-size: 13.5px;
    font-weight: 700;
  }

  .menu-sub {
    color: var(--ink-3);
    font-size: 11.5px;

    b {
      color: var(--brand);
      font-weight: 700;
    }
  }
}

.menu-row {
  display: flex;
  align-items: center;
  gap: 9px;
  width: 100%;
  padding: 8px 10px;
  border: 0;
  border-radius: var(--radius-sm);
  background: none;
  color: var(--ink-2);
  font-size: 13px;
  text-align: left;
  cursor: pointer;

  :deep(svg) {
    flex: none;
    color: var(--ink-3);
  }

  &:hover {
    background: var(--brand-tint);
    color: var(--brand);

    :deep(svg) {
      color: var(--brand);
    }
  }

  &.danger:hover {
    background: var(--trade-tint);
    color: var(--trade);

    :deep(svg) {
      color: var(--trade);
    }
  }
}

.menu-sep {
  height: 1px;
  margin: 4px 8px;
  background: var(--line);
}

.menu-enter-active,
.menu-leave-active {
  transition: opacity 0.16s ease, transform 0.16s var(--ease);
}

.menu-enter-from,
.menu-leave-to {
  opacity: 0;
  transform: translateY(-4px);
}

/* ---------- main nav ---------- */
.sentinel {
  height: 1px;
}

.mainnav {
  position: sticky;
  top: 0;
  z-index: 40;
  background: var(--surface);
  border-bottom: 1px solid var(--line);
  transition: box-shadow 0.25s var(--ease);

  &.stuck {
    box-shadow: var(--shadow-sm);
  }
}

.mainnav-inner {
  display: flex;
  align-items: center;
  gap: 2px;
  height: 44px;
}

.nav-item {
  position: relative;
  padding: 0 18px;
  height: 44px;
  line-height: 44px;
  font-size: 15px;
  color: var(--ink-2);
  white-space: nowrap;

  &:hover {
    color: var(--brand);
  }

  &.on {
    color: var(--brand);
    font-weight: 700;

    &::after {
      content: '';
      position: absolute;
      left: 18px;
      right: 18px;
      bottom: 7px;
      height: 2px;
      border-radius: var(--radius-pill);
      background: var(--brand);
    }
  }
}

.nav-sub {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  padding: 0 14px;
  height: 44px;
  color: var(--ink-3);
  font-size: 13.5px;
  white-space: nowrap;

  &:hover,
  &.on {
    color: var(--brand);
  }
}

.nav-promo {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  margin-left: auto;
  padding: 0 14px;
  height: 28px;
  border-radius: var(--radius-pill);
  background: var(--brand-tint);
  color: var(--brand);
  font-size: 12.5px;
  font-weight: 600;
  white-space: nowrap;
}

.hamburger {
  display: none;
}

.mobile-sheet {
  display: none;
}

.page {
  flex: 1;
  padding: 18px 0 44px;
}

/* ---------- footer ---------- */
.site-foot {
  border-top: 1px solid var(--line);
  background: var(--surface);
  padding: 28px 0 20px;
}

.assure {
  display: grid;
  grid-template-columns: repeat(4, 1fr);
  gap: 16px;
  padding-bottom: 24px;

  li {
    display: flex;
    align-items: center;
    gap: 10px;
    color: var(--ink-3);
    font-size: 12px;
    line-height: 1.45;

    :deep(svg) {
      color: var(--brand);
      flex: none;
    }

    strong {
      display: block;
      color: var(--ink);
      font-size: 13px;
      font-weight: 600;
    }
  }
}

.foot-cols {
  display: grid;
  grid-template-columns: minmax(220px, 300px) 1fr;
  gap: 40px;
  padding-top: 8px;
}

.foot-brand {
  display: grid;
  gap: 8px;
  justify-content: start;

  p {
    font-size: 15px;
    font-weight: 700;
  }

  small {
    color: var(--ink-3);
    font-size: 12px;
    line-height: 1.7;
  }
}

.foot-links {
  display: grid;
  grid-template-columns: repeat(4, 1fr);
  gap: 20px;

  section {
    display: grid;
    gap: 6px;
  }

  h4 {
    font-size: 13px;
    margin-bottom: 4px;
  }

  a {
    color: var(--ink-3);
    font-size: 12.5px;
    cursor: pointer;

    &:hover {
      color: var(--brand);
    }
  }
}

.foot-legal {
  margin-top: 22px;
  padding-top: 14px;
  border-top: 1px solid var(--line);
  color: var(--ink-3);
  font-size: 12px;
}

.toast {
  position: fixed;
  left: 50%;
  bottom: 34px;
  z-index: 90;
  transform: translateX(-50%);
  display: flex;
  align-items: center;
  gap: 9px;
  padding: 12px 18px;
  border-radius: var(--radius-pill);
  background: var(--toast-bg);
  color: var(--toast-ink);
  box-shadow: var(--shadow-md);
  font-size: 13px;
  max-width: min(92vw, 520px);

  :deep(svg) {
    color: var(--toast-accent);
  }

  a {
    margin-left: 2px;
    padding-left: 10px;
    border-left: 1px solid color-mix(in srgb, currentColor 26%, transparent);
    color: var(--toast-accent);
    font-weight: 600;
    white-space: nowrap;
  }
}

.toast-enter-active,
.toast-leave-active {
  transition: opacity 0.25s var(--ease), transform 0.25s var(--ease);
}

.toast-enter-from,
.toast-leave-to {
  opacity: 0;
  transform: translate(-50%, 8px);
}

.sheet-enter-active,
.sheet-leave-active {
  transition: opacity 0.2s;
}

.sheet-enter-from,
.sheet-leave-to {
  opacity: 0;
}

@media (max-width: 900px) {
  .masthead-inner {
    grid-template-columns: auto 1fr auto;
    gap: 14px;
  }

  .search {
    display: none;
  }

  .account-text,
  .nav-sub {
    display: none;
  }

  .hamburger {
    display: inline-grid;
  }

  .nav-promo {
    font-size: 12px;
  }

  .mobile-sheet {
    position: sticky;
    top: 44px;
    z-index: 45;
    display: flex;
    gap: 6px;
    overflow-x: auto;
    padding: 8px 16px;
    border-bottom: 1px solid var(--line);
    background: var(--surface);

    a {
      display: inline-flex;
      align-items: center;
      gap: 5px;
      flex: none;
      padding: 6px 14px;
      border: 1px solid var(--line);
      border-radius: var(--radius-pill);
      color: var(--ink-2);
      font-size: 13px;
      white-space: nowrap;
    }
  }

  .assure {
    grid-template-columns: repeat(2, 1fr);
  }

  .foot-cols {
    grid-template-columns: 1fr;
    gap: 20px;
  }

  .foot-links {
    grid-template-columns: repeat(2, 1fr);
    gap: 16px;
  }
}
</style>
