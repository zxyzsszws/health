<script setup lang="ts">
import { computed, onMounted, onBeforeUnmount, ref, watch } from 'vue';
import { useRoute, useRouter } from 'vue-router';
import Icon from '@/components/Icon.vue';
import BrandLogo from '@/components/BrandLogo.vue';
import { useCartStore } from '@/stores/cart';
import { useConfigStore } from '@/stores/config';
import { useUserStore } from '@/stores/user';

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

const sentinel = ref<HTMLElement | null>(null);
let observer: IntersectionObserver | null = null;

const navs = [
  { label: '商城首页', to: '/shop', nav: 'shop' },
  { label: '全部商品', to: '/shop/list', nav: 'list' },
  { label: '购物车', to: '/cart', nav: 'cart' },
  { label: '健康档案', to: '/health', nav: 'health' },
  { label: '体质自评', to: '/ai/tongue', nav: 'ai' },
  { label: '养生社区', to: '/community', nav: 'community' },
  { label: '个人中心', to: '/user', nav: 'user' },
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

watch(() => route.fullPath, closeMobile);

onMounted(() => {
  // SYS_CONFIG 全站可见（页脚包邮文案、购物车门槛），进站先拉一次
  void config.ensureLoaded();
  if (!sentinel.value) return;
  observer = new IntersectionObserver(([entry]) => (navStuck.value = !entry.isIntersecting), {
    threshold: 0,
  });
  observer.observe(sentinel.value);
});

onBeforeUnmount(() => observer?.disconnect());
</script>

<template>
  <div class="shell">
    <div class="utility">
      <div class="container utility-inner">
        <p class="utility-note">
          <Icon name="seal-check" :size="15" />
          <span>日常健康记录与问卷自评，个人档案按登录账号隔离</span>
        </p>
        <nav class="utility-links">
          <template v-if="user.loggedIn">
            <RouterLink to="/user">你好，{{ user.nickname }}</RouterLink>
            <span class="sep"></span>
            <RouterLink to="/user">会员等级 {{ user.level }}</RouterLink>
            <span class="sep"></span>
            <RouterLink to="/user/orders">我的订单</RouterLink>
            <span class="sep"></span>
            <RouterLink to="/community">养生社区</RouterLink>
          </template>
          <template v-else>
            <RouterLink to="/login">登录</RouterLink>
            <span class="sep"></span>
            <RouterLink to="/login?mode=register">注册</RouterLink>
            <span class="sep"></span>
            <RouterLink to="/shop/list">浏览商品</RouterLink>
          </template>
          <span class="sep"></span>
          <button class="theme-btn" type="button" @click="user.toggleTheme()">
            <Icon :name="user.theme === 'dark' ? 'sun' : 'sun-dim'" :size="14" />
            <span>{{ user.theme === 'dark' ? '浅色' : '深色' }}</span>
          </button>
        </nav>
      </div>
    </div>

    <header class="masthead">
      <div class="container masthead-inner">
        <RouterLink to="/shop" class="brand">
          <span class="brand-mark"><BrandLogo :size="27" /></span>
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
              @blur="suggestOpen = false"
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
          <RouterLink to="/cart" class="cart-btn">
            <Icon name="cart-simple" :size="20" />
            <span>购物车</span>
            <b v-if="cart.count" class="cart-badge num">{{ cart.count }}</b>
          </RouterLink>
          <RouterLink :to="user.loggedIn ? '/user' : '/login'" class="account">
            <span class="avatar"><img v-if="user.profile?.avatarUrl" :src="user.profile.avatarUrl" alt="头像" style="width:100%;height:100%;object-fit:cover;border-radius:inherit" /><template v-else>{{ user.loggedIn ? user.nickname.slice(0, 1) : '?' }}</template></span>
            <span class="account-text">
              <strong>{{ user.loggedIn ? user.nickname : '登录 / 注册' }}</strong>
              <em class="num">{{ user.loggedIn ? `${user.points} 积分` : '未登录' }}</em>
            </span>
          </RouterLink>
        </div>

        <button class="hamburger icon-btn" type="button" aria-label="打开菜单" @click="mobileMenuOpen = !mobileMenuOpen">
          <Icon :name="mobileMenuOpen ? 'x' : 'grid'" :size="18" />
        </button>
      </div>
      <p class="hot-strip container">
        <span>热搜</span>
        <button v-for="word in hotWords.slice(0, 4)" :key="word" type="button" @click="submitSearch(word)">
          {{ word }}
        </button>
        <RouterLink to="/shop/list" class="hot-more">全部商品</RouterLink>
      </p>
    </header>

    <div ref="sentinel" class="sentinel"></div>
    <nav class="mainnav" :class="{ stuck: navStuck }">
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
        <RouterLink to="/ai/tongue" class="nav-promo">
          <Icon name="scan" :size="15" />
          <span>体质自评，九维得分</span>
        </RouterLink>
      </div>
    </nav>

    <Transition name="sheet">
      <div v-if="mobileMenuOpen" class="mobile-sheet">
        <RouterLink v-for="item in navs" :key="item.to" :to="item.to">{{ item.label }}</RouterLink>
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
              <h4>服务</h4>
              <RouterLink to="/ai/tongue">体质自评</RouterLink><RouterLink to="/health">健康档案与方案</RouterLink><RouterLink to="/community">养生社区</RouterLink><span>随访提醒（未开放）</span>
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
  </div>
</template>

<style scoped lang="scss">
.shell {
  display: flex;
  flex-direction: column;
  min-height: 100dvh;
}

/* utility tier */
.utility {
  background: var(--surface-2);
  border-bottom: 1px solid var(--line);
  font-size: 12px;
  color: var(--ink-3);
}

.utility-inner {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 16px;
  height: 34px;
}

.utility-note {
  display: flex;
  align-items: center;
  gap: 6px;
  overflow: hidden;
  white-space: nowrap;
  text-overflow: ellipsis;

  :deep(svg) {
    color: var(--brand);
    flex: none;
  }
}

.utility-links {
  display: flex;
  align-items: center;
  gap: 10px;
  flex: none;

  a:hover,
  .theme-btn:hover {
    color: var(--brand);
  }

  .sep {
    width: 1px;
    height: 10px;
    background: var(--line-2);
  }
}

.theme-btn {
  display: inline-flex;
  align-items: center;
  gap: 4px;
  border: 0;
  background: none;
  color: inherit;
  font-size: 12px;
  cursor: pointer;
}

/* masthead
   层序：sticky 主导航 40 < masthead 60 < 购物车抽屉 80/90
   头部高于导航，搜索联想面板才不会被导航条压住 */
.masthead {
  position: relative;
  z-index: 60;
  background: var(--surface);
  padding: 16px 0 8px;
}

.masthead-inner {
  display: grid;
  grid-template-columns: auto minmax(280px, 620px) auto;
  align-items: center;
  gap: 28px;
}

.brand {
  display: flex;
  align-items: center;
  gap: 10px;
}

.brand-mark {
  display: grid;
  place-items: center;
  width: 40px;
  height: 40px;
  border-radius: var(--radius-md);
  background: var(--brand);
  color: var(--on-brand);
  box-shadow: var(--shadow-sm);
}

.brand-text {
  display: grid;
  line-height: 1.1;

  strong {
    font-size: 19px;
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
}

.search-box {
  display: flex;
  align-items: center;
  height: 44px;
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
    height: 36px;
    padding: 0 20px;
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
  gap: 12px;
}

.cart-btn {
  position: relative;
  display: inline-flex;
  align-items: center;
  gap: 7px;
  height: 40px;
  padding: 0 18px;
  border: 1px solid var(--line-2);
  border-radius: var(--radius-pill);
  background: var(--surface-2);
  font-weight: 600;
  cursor: pointer;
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
  top: -6px;
  right: -4px;
  min-width: 19px;
  height: 19px;
  padding: 0 5px;
  border-radius: var(--radius-pill);
  background: var(--trade);
  color: var(--on-strong);
  font-size: 11px;
  line-height: 19px;
}

.account {
  display: flex;
  align-items: center;
  gap: 9px;

  .avatar {
    display: grid;
    place-items: center;
    width: 36px;
    height: 36px;
    border-radius: var(--radius-pill);
    background: var(--brand-tint);
    border: 1px solid var(--brand-line);
    color: var(--brand);
    font-weight: 700;
  }

  .account-text {
    display: grid;
    line-height: 1.25;

    strong {
      font-size: 13px;
      font-weight: 600;
    }

    em {
      font-style: normal;
      font-size: 11px;
      color: var(--ink-3);
    }
  }
}

.hot-strip {
  display: flex;
  align-items: center;
  gap: 12px;
  margin-top: 8px;
  font-size: 12px;
  color: var(--ink-3);

  button {
    border: 0;
    background: none;
    color: var(--ink-2);
    font-size: 12px;
    cursor: pointer;

    &:hover {
      color: var(--brand);
    }
  }

  .hot-more {
    margin-left: auto;
    color: var(--brand);
  }
}

/* main nav */
.sentinel {
  height: 1px;
}

.mainnav {
  position: sticky;
  top: 0;
  z-index: 40;
  background: var(--surface);
  border-top: 1px solid var(--line);
  border-bottom: 1px solid var(--line);
  transition: box-shadow 0.25s var(--ease);

  &.stuck {
    box-shadow: var(--shadow-sm);
  }
}

.mainnav-inner {
  display: flex;
  align-items: center;
  gap: 4px;
  height: 46px;
}

.nav-item {
  position: relative;
  padding: 0 16px;
  height: 46px;
  line-height: 46px;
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
      left: 16px;
      right: 16px;
      bottom: 8px;
      height: 2px;
      border-radius: var(--radius-pill);
      background: var(--brand);
    }
  }
}

.nav-promo {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  margin-left: auto;
  padding: 0 14px;
  height: 30px;
  border-radius: var(--radius-pill);
  background: var(--brand-tint);
  color: var(--brand);
  font-size: 13px;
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
  padding: 20px 0 44px;
}

/* footer */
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
  transform: translate(-50%, 12px);
}

.sheet-enter-active,
.sheet-leave-active {
  transition: opacity 0.2s, transform 0.2s;
}

.sheet-enter-from,
.sheet-leave-to {
  opacity: 0;
  transform: translateY(-8px);
}

@media (max-width: 1080px) {
  .masthead-inner {
    grid-template-columns: auto 1fr auto;
    gap: 16px;
  }

  .hot-strip {
    display: none;
  }
}

@media (max-width: 860px) {
  .utility {
    display: none;
  }

  .masthead-inner {
    grid-template-columns: auto 1fr auto auto;
    padding-bottom: 4px;
  }

  .brand-text {
    display: none;
  }

  .account .account-text {
    display: none;
  }

  .cart-btn span {
    display: none;
  }

  .cart-btn {
    padding: 0 12px;
  }

  .mainnav {
    display: none;
  }

  .hamburger {
    display: grid;
  }

  .mobile-sheet {
    display: grid;
    gap: 2px;
    padding: 8px 16px 14px;
    border-bottom: 1px solid var(--line);
    background: var(--surface);

    a {
      padding: 10px 0;
      border-bottom: 1px solid var(--line);
      font-size: 15px;
    }
  }

  .assure {
    grid-template-columns: repeat(2, 1fr);
  }

  .foot-cols {
    grid-template-columns: 1fr;
    gap: 24px;
  }
}

@media (max-width: 520px) {
  .search-box .search-go span {
    display: none;
  }

  .masthead-inner {
    grid-template-columns: auto minmax(0, 1fr) auto auto;
    gap: 10px;
  }

  .account {
    display: none;
  }

  .hot-strip .hot-more {
    display: none;
  }

  .foot-links {
    grid-template-columns: repeat(2, 1fr);
  }
}
</style>
