<script setup lang="ts">
import { computed } from 'vue'
import { useRoute, RouterLink, RouterView } from 'vue-router'
import { useUserStore } from '@/stores/user'
import { useShopStore } from '@/stores/shop'

const route = useRoute()
const user = useUserStore()
const shop = useShopStore()

const navs = [
  { key: 'home', label: '调养台', to: '/' },
  { key: 'health', label: '健康档案', to: '/health' },
  { key: 'ai', label: 'AI 舌诊', to: '/ai/tongue' },
  { key: 'shop', label: '调养商城', to: '/shop' },
  { key: 'community', label: '调养社区', to: '/community' },
  { key: 'user', label: '我的海屋', to: '/user' },
]

const activeNav = computed(() => (route.meta.nav as string) ?? 'home')
const pageTitle = computed(() => (route.meta.title as string) ?? '')
const today = computed(() => {
  const d = new Date()
  const week = ['日', '一', '二', '三', '四', '五', '六'][d.getDay()]
  return `${d.getFullYear()} 年 ${d.getMonth() + 1} 月 ${d.getDate()} 日 · 周${week}`
})
</script>

<template>
  <div class="shell">
    <aside class="rail">
      <router-link to="/" class="brand">
        <span class="brand-name">海屋筹</span>
        <span class="brand-sub">添筹记 · {{ user.streakDays }} 天</span>
      </router-link>

      <nav aria-label="主导航">
        <router-link
          v-for="n in navs"
          :key="n.key"
          :to="n.to"
          class="nav-item"
          :class="{ active: activeNav === n.key }"
        >
          <span class="nav-notch" aria-hidden="true" />
          <span class="nav-label">{{ n.label }}</span>
          <span v-if="n.key === 'shop' && shop.cartCount" class="nav-badge num-data">{{ shop.cartCount }}</span>
        </router-link>
      </nav>

      <div class="rail-foot">
        <p class="foot-quote">海水三变，辄下一筹。</p>
        <p class="foot-note">身体的每次好转，都值得记一笔。</p>
      </div>
    </aside>

    <div class="main">
      <header class="topbar">
        <h1 class="page-title">{{ pageTitle }}</h1>
        <div class="top-right">
          <span class="date num-data">{{ today }}</span>
          <span class="divider" aria-hidden="true" />
          <router-link to="/user" class="who">
            <span class="who-name">{{ user.name }}</span>
            <span class="who-level">{{ user.level }}</span>
          </router-link>
        </div>
      </header>
      <main class="content">
        <RouterView />
      </main>
    </div>
  </div>
</template>

<style scoped lang="scss">
.shell {
  display: flex;
  min-height: 100vh;
}

.rail {
  width: $rail-w;
  flex: none;
  background: $ink;
  color: #e8ede8;
  display: flex;
  flex-direction: column;
  position: sticky;
  top: 0;
  height: 100vh;
  padding: 26px 0 20px;
}

.brand {
  display: flex;
  flex-direction: column;
  gap: 2px;
  padding: 0 26px 26px;
  text-decoration: none;

  .brand-name {
    font-family: $serif;
    font-size: 26px;
    font-weight: 600;
    letter-spacing: 0.08em;
    color: #f2f5f0;
  }

  .brand-sub {
    font-size: 12px;
    color: rgba(232, 237, 232, 0.55);
  }
}

nav {
  display: flex;
  flex-direction: column;
  margin-top: 6px;
}

.nav-item {
  position: relative;
  display: flex;
  align-items: center;
  gap: 10px;
  padding: 11px 26px 11px 32px;
  color: rgba(232, 237, 232, 0.72);
  text-decoration: none;
  font-size: 14px;
  transition: color 0.15s;

  .nav-notch {
    position: absolute;
    left: 20px;
    top: 50%;
    transform: translateY(-50%);
    width: 3px;
    height: 0;
    border-radius: 2px;
    background: $cinnabar;
    transition: height 0.18s ease;
  }

  &:hover {
    color: #f2f5f0;
  }

  &.active {
    color: #ffffff;
    background: rgba(255, 255, 255, 0.06);

    .nav-notch {
      height: 20px;
    }

    .nav-label {
      font-weight: 600;
    }
  }
}

.nav-badge {
  margin-left: auto;
  font-size: 12px;
  color: rgba(232, 237, 232, 0.6);
}

.rail-foot {
  margin-top: auto;
  padding: 0 26px;

  .foot-quote {
    margin: 0 0 6px;
    font-family: $serif;
    font-size: 13px;
    line-height: 1.9;
    color: rgba(232, 237, 232, 0.68);
    letter-spacing: 0.04em;
  }

  .foot-note {
    margin: 0;
    font-size: 12px;
    color: rgba(232, 237, 232, 0.38);
  }
}

.main {
  flex: 1;
  min-width: 0;
  display: flex;
  flex-direction: column;
}

.topbar {
  display: flex;
  align-items: baseline;
  justify-content: space-between;
  padding: 22px 32px 18px;
  border-bottom: 1px solid $line;
  background: $paper;
  position: sticky;
  top: 0;
  z-index: 5;
}

.page-title {
  font-size: 20px;
  margin: 0;
}

.top-right {
  display: flex;
  align-items: center;
  gap: 14px;
  font-size: 13px;
  color: $text-2;

  .divider {
    width: 1px;
    height: 14px;
    background: $line-strong;
  }
}

.who {
  display: flex;
  align-items: baseline;
  gap: 8px;
  text-decoration: none;
  color: $text-1;

  .who-name {
    font-family: $serif;
    font-weight: 600;
  }

  .who-level {
    font-size: 12px;
    color: $cinnabar;
    border: 1px solid rgba(181, 66, 54, 0.35);
    border-radius: $radius-chip;
    padding: 0 6px;
    line-height: 18px;
  }
}

.content {
  flex: 1;
  padding: 26px 32px 48px;
  max-width: $content-max + 64px;
}
</style>
