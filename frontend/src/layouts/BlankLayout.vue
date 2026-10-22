<script setup lang="ts">
import BrandLogo from '@/components/BrandLogo.vue';
import Icon from '@/components/Icon.vue';
import { useUserStore } from '@/stores/user';

const user = useUserStore();
</script>

<template>
  <div class="blank">
    <header class="blank-head">
      <RouterLink to="/shop" class="brand">
        <span class="brand-mark"><BrandLogo :size="24" /></span>
        <span class="brand-text">
          <strong>海屋筹</strong>
          <em>HAIWU CHOU</em>
        </span>
      </RouterLink>
      <nav class="blank-links">
        <RouterLink to="/shop"><Icon name="storefront" :size="14" /><span>回到商城</span></RouterLink>
        <button class="theme-btn" type="button" @click="user.toggleTheme()">
          <Icon :name="user.theme === 'dark' ? 'sun' : 'sun-dim'" :size="14" />
          <span>{{ user.theme === 'dark' ? '浅色' : '深色' }}</span>
        </button>
      </nav>
    </header>

    <main class="blank-body"><RouterView /></main>

    <footer class="blank-foot">
      <p>海屋筹 UI 演示。账号、地址数据由本地 haiwu-user 服务处理；商品、订单与健康数据仍为示例内容。</p>
      <p class="links"><a>隐私条款</a><span></span><a>用户协议</a><span></span><a>联系客服 400-826-1190</a></p>
    </footer>
  </div>
</template>

<style scoped lang="scss">
.blank {
  display: flex;
  flex-direction: column;
  min-height: 100dvh;
}

.blank-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 16px;
  width: 100%;
  max-width: var(--container);
  margin-inline: auto;
  padding: 18px 16px;
}

.brand {
  display: flex;
  align-items: center;
  gap: 9px;
}

.brand-mark {
  display: grid;
  place-items: center;
  width: 34px;
  height: 34px;
  border-radius: var(--radius-md);
  background: var(--brand);
  color: var(--on-brand);
}

.brand-text {
  display: grid;
  line-height: 1.1;

  strong {
    font-size: 17px;
    letter-spacing: 0.02em;
  }

  em {
    font-style: normal;
    font-size: 10px;
    letter-spacing: 0.16em;
    color: var(--ink-3);
  }
}

.blank-links {
  display: flex;
  align-items: center;
  gap: 16px;
  font-size: 13px;
  color: var(--ink-2);

  a {
    display: inline-flex;
    align-items: center;
    gap: 5px;

    &:hover {
      color: var(--brand);
    }
  }
}

.theme-btn {
  display: inline-flex;
  align-items: center;
  gap: 4px;
  border: 0;
  background: none;
  color: inherit;
  font-size: 13px;
  cursor: pointer;

  &:hover {
    color: var(--brand);
  }
}

.blank-body {
  flex: 1;
  display: flex;
}

.blank-foot {
  padding: 22px 16px 30px;
  text-align: center;
  color: var(--ink-3);
  font-size: 12px;
  line-height: 1.7;

  .links {
    display: flex;
    align-items: center;
    justify-content: center;
    gap: 12px;
    margin-top: 6px;

    a {
      cursor: pointer;

      &:hover {
        color: var(--brand);
      }
    }

    span {
      width: 1px;
      height: 10px;
      background: var(--line-2);
    }
  }
}
</style>
