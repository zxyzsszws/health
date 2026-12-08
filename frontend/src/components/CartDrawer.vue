<script setup lang="ts">
import { ref, watch } from 'vue';
import Icon from '@/components/Icon.vue';
import { useCartStore } from '@/stores/cart';
import { yuan } from '@/utils/format';

const cart = useCartStore();
const panel = ref<HTMLElement | null>(null);

watch(
  () => cart.drawerOpen,
  (open) => {
    if (open) window.setTimeout(() => panel.value?.focus(), 60);
  }
);

function checkout() {
  cart.toast = `已生成示例订单，应付 ¥${yuan(cart.subtotal)}`;
  cart.clear();
  cart.drawerOpen = false;
  window.setTimeout(() => (cart.toast = ''), 2600);
}
</script>

<template>
  <Transition name="drawer">
    <div v-if="cart.drawerOpen" class="drawer-root">
      <button class="scrim" type="button" aria-label="关闭购物车" @click="cart.drawerOpen = false"></button>
      <aside ref="panel" class="panel" tabindex="-1" aria-label="购物车">
        <header class="panel-head">
          <h2>购物车<em class="num" v-if="cart.count">（{{ cart.count }} 件）</em></h2>
          <button class="icon-btn" type="button" @click="cart.drawerOpen = false" aria-label="关闭">
            <Icon name="x" :size="16" />
          </button>
        </header>

        <div v-if="cart.lines.length" class="panel-body">
          <ul class="lines">
            <li v-for="line in cart.lines" :key="line.product.id" class="line">
              <img :src="line.product.image" :alt="line.product.imageAlt" />
              <div class="line-info">
                <p class="line-name">{{ line.product.name }}</p>
                <p class="line-meta">{{ line.product.brand }} · {{ line.product.category }}</p>
                <div class="line-bottom">
                  <span class="price num">
                    <i class="sym">¥</i>{{ yuan(line.product.price) }}
                  </span>
                  <div class="stepper">
                    <button type="button" aria-label="减少" @click="cart.setQty(line.product.id, line.qty - 1)">
                      <Icon name="minus" :size="13" />
                    </button>
                    <span class="num">{{ line.qty }}</span>
                    <button type="button" aria-label="增加" @click="cart.setQty(line.product.id, line.qty + 1)">
                      <Icon name="plus" :size="13" />
                    </button>
                  </div>
                </div>
              </div>
              <button class="line-del" type="button" @click="cart.remove(line.product.id)" aria-label="移出购物车">
                <Icon name="trash" :size="15" />
              </button>
            </li>
          </ul>
          <p class="ship-hint">
            <Icon name="truck" :size="15" />
            <span v-if="cart.freeShipping">已满 199 元，自营仓包邮</span>
            <span v-else>再买 ¥{{ yuan(199 - cart.subtotal) }} 免运费</span>
          </p>
        </div>

        <div v-else class="empty panel-empty">
          <Icon name="cart-simple" :size="30" />
          <strong>购物车还是空的</strong>
          <span>按体质选品更快，楼层里有搭配好的方案。</span>
          <RouterLink to="/shop" class="btn ghost sm" @click="cart.drawerOpen = false">去逛商城</RouterLink>
        </div>

        <footer class="panel-foot">
          <div class="total">
            <span>合计</span>
            <strong class="price num"><i class="sym">¥</i>{{ yuan(cart.subtotal) }}</strong>
          </div>
          <button class="btn trade lg" type="button" :disabled="!cart.lines.length" @click="checkout">
            去结算
          </button>
        </footer>
      </aside>
    </div>
  </Transition>
</template>

<style scoped lang="scss">
.drawer-root {
  position: fixed;
  inset: 0;
  z-index: 80;
}

.scrim {
  position: absolute;
  inset: 0;
  width: 100%;
  border: 0;
  background: var(--scrim);
  cursor: default;
}

.panel {
  position: absolute;
  top: 0;
  right: 0;
  display: flex;
  flex-direction: column;
  width: min(420px, 100%);
  height: 100%;
  background: var(--surface);
  border-left: 1px solid var(--line);
  box-shadow: var(--shadow-md);
  outline: none;
}

.panel-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  padding: 18px 20px;
  border-bottom: 1px solid var(--line);

  h2 {
    font-size: 17px;
    font-weight: 700;

    em {
      margin-left: 4px;
      font-style: normal;
      color: var(--ink-3);
      font-size: 13px;
      font-weight: 400;
    }
  }
}

.panel-body {
  flex: 1;
  overflow-y: auto;
  padding: 8px 20px 16px;
}

.lines {
  display: grid;
}

.line {
  position: relative;
  display: grid;
  grid-template-columns: 82px 1fr;
  gap: 14px;
  padding: 16px 0;
  border-bottom: 1px solid var(--line);

  img {
    width: 82px;
    height: 82px;
    border-radius: var(--radius-md);
    object-fit: cover;
    background: var(--surface-3);
  }
}

.line-info {
  display: grid;
  align-content: start;
  gap: 4px;
  padding-right: 26px;
}

.line-name {
  font-size: 13.5px;
  font-weight: 600;
  line-height: 1.45;
  display: -webkit-box;
  -webkit-line-clamp: 2;
  line-clamp: 2;
  -webkit-box-orient: vertical;
  overflow: hidden;
}

.line-meta {
  color: var(--ink-3);
  font-size: 12px;
}

.line-bottom {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  margin-top: 6px;

  .price {
    font-size: 16px;
  }
}

.line-del {
  position: absolute;
  top: 16px;
  right: 0;
  display: grid;
  place-items: center;
  width: 24px;
  height: 24px;
  border: 0;
  border-radius: var(--radius-pill);
  background: none;
  color: var(--ink-3);
  cursor: pointer;

  &:hover {
    color: var(--trade);
    background: var(--trade-tint);
  }
}

.stepper {
  display: inline-flex;
  align-items: center;
  border: 1px solid var(--line-2);
  border-radius: var(--radius-pill);
  overflow: hidden;

  button {
    display: grid;
    place-items: center;
    width: 26px;
    height: 26px;
    border: 0;
    background: var(--surface-2);
    color: var(--ink-2);
    cursor: pointer;

    &:hover {
      color: var(--brand);
      background: var(--brand-tint);
    }
  }

  span {
    min-width: 30px;
    text-align: center;
    font-size: 13px;
    font-weight: 600;
  }
}

.ship-hint {
  display: flex;
  align-items: center;
  gap: 8px;
  margin-top: 14px;
  padding: 10px 12px;
  border-radius: var(--radius-md);
  background: var(--brand-tint);
  color: var(--brand);
  font-size: 12.5px;
}

@media (max-width: 420px) {
  .panel-body {
    padding: 8px 14px 14px;
  }

  .line {
    grid-template-columns: 68px 1fr;
    gap: 12px;
  }

  .line-info {
    padding-right: 20px;
  }

  .line-del {
    right: -4px;
  }

  .line-bottom {
    gap: 8px;
  }
}

.panel-empty {
  flex: 1;

  :deep(svg) {
    color: var(--ink-3);
  }
}

.panel-foot {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 16px;
  padding: 16px 20px calc(16px + env(safe-area-inset-bottom));
  border-top: 1px solid var(--line);
  background: var(--surface-2);

  .total {
    display: grid;
    line-height: 1.2;

    span {
      font-size: 12px;
      color: var(--ink-3);
    }

    .price {
      font-size: 22px;
    }
  }

  .btn:disabled {
    opacity: 0.45;
    cursor: not-allowed;
  }
}

.drawer-enter-active,
.drawer-leave-active {
  transition: opacity 0.24s var(--ease);

  .panel {
    transition: transform 0.3s var(--ease);
  }
}

.drawer-enter-from,
.drawer-leave-to {
  opacity: 0;

  .panel {
    transform: translateX(24px);
  }
}

@media (max-width: 520px) {
  .panel {
    width: 100%;
  }
}
</style>
