<script setup lang="ts">
import { onBeforeUnmount, onMounted, ref } from 'vue';
import Icon from '@/components/Icon.vue';
import { banners } from '@/api/shop';

const current = ref(0);
const hovered = ref(false);
const reduce = ref(false);
let timer: number | undefined;

function show(index: number) {
  current.value = (index + banners.length) % banners.length;
}

function start() {
  stop();
  if (reduce.value) return;
  timer = window.setInterval(() => {
    if (!hovered.value) show(current.value + 1);
  }, 5200);
}

function stop() {
  if (timer) window.clearInterval(timer);
}

onMounted(() => {
  reduce.value = window.matchMedia('(prefers-reduced-motion: reduce)').matches;
  start();
});

onBeforeUnmount(stop);
</script>

<template>
  <section
    class="carousel"
    @mouseenter="hovered = true"
    @mouseleave="hovered = false"
    aria-roledescription="轮播"
  >
    <div class="track" :style="{ transform: `translateX(-${current * 100}%)` }">
      <article
        v-for="(b, i) in banners"
        :key="b.id"
        class="slide"
        :aria-hidden="i !== current"
        :inert="i !== current"
      >
        <img :src="b.image" :alt="b.imageAlt" :loading="i === 0 ? 'eager' : 'lazy'" />
        <div class="slide-copy">
          <h2>{{ b.title }}</h2>
          <p>{{ b.body }}</p>
          <RouterLink :to="i === 2 ? '/health/assessment' : '/shop/list'" class="btn lg primary">
            <span>{{ b.action }}</span>
            <Icon name="arrow-right" :size="16" />
          </RouterLink>
        </div>
      </article>
    </div>

    <button class="nav prev" type="button" aria-label="上一张" @click="show(current - 1)">
      <Icon name="caret-right" :size="16" style="transform: rotate(180deg)" />
    </button>
    <button class="nav next" type="button" aria-label="下一张" @click="show(current + 1)">
      <Icon name="caret-right" :size="16" />
    </button>

    <div class="dots" role="tablist" aria-label="选择横幅">
      <button
        v-for="(b, i) in banners"
        :key="b.id"
        type="button"
        role="tab"
        :aria-selected="current === i"
        :class="{ on: current === i }"
        @click="show(i)"
      >
        <span class="dot-label">{{ ['选品', '监测', '自评'][i] }}</span>
      </button>
    </div>
  </section>
</template>

<style scoped lang="scss">
.carousel {
  position: relative;
  height: 100%;
  min-height: 340px;
  border-radius: var(--radius-card);
  overflow: hidden;
  background: var(--surface-3);
}

.track {
  display: flex;
  height: 100%;
  transition: transform 0.6s var(--ease);
}

.slide {
  position: relative;
  flex: 0 0 100%;
  min-width: 0;
  height: 100%;

  img {
    width: 100%;
    height: 100%;
    object-fit: cover;
  }

  &::before {
    content: '';
    position: absolute;
    inset: 0;
    z-index: 1;
    pointer-events: none;
    background: linear-gradient(
      90deg,
      rgba(6, 16, 28, 0.84) 0%,
      rgba(6, 16, 28, 0.66) 44%,
      rgba(6, 16, 28, 0.24) 72%,
      rgba(6, 16, 28, 0) 100%
    );
  }
}

.slide-copy {
  position: absolute;
  inset: 0;
  z-index: 2;
  display: flex;
  flex-direction: column;
  align-items: flex-start;
  justify-content: center;
  gap: 8px;
  padding: 0 clamp(20px, 5%, 56px);
  max-width: 62%;

  h2 {
    font-size: clamp(22px, 2.5vw, 34px);
    font-weight: 700;
    line-height: 1.2;
    letter-spacing: -0.02em;
    text-wrap: balance;
    color: var(--on-strong);
  }

  p {
    color: rgba(243, 248, 253, 0.86);
    font-size: 14px;
    max-width: 34ch;
  }

  .btn {
    margin-top: 10px;
  }
}


.nav {
  position: absolute;
  z-index: 2;
  top: 50%;
  transform: translateY(-50%);
  display: grid;
  place-items: center;
  width: 34px;
  height: 34px;
  border: 1px solid var(--line);
  border-radius: var(--radius-pill);
  background: color-mix(in srgb, var(--surface) 80%, transparent);
  color: var(--ink);
  cursor: pointer;
  opacity: 0;
  transition: opacity 0.2s, background 0.2s;

  &.prev {
    left: 14px;
  }

  &.next {
    right: 14px;
  }
}

.dots {
  position: absolute;
  z-index: 2;
  left: clamp(20px, 5%, 56px);
  bottom: 18px;
  display: flex;
  gap: 8px;
}

.dots button {
  display: flex;
  align-items: center;
  gap: 6px;
  height: 22px;
  padding: 0 10px;
  border: 1px solid rgba(243, 248, 253, 0.32);
  border-radius: var(--radius-pill);
  background: rgba(6, 16, 28, 0.52);
  color: var(--on-strong);
  font-size: 11.5px;
  cursor: pointer;
  transition: background 0.2s, color 0.2s;

  &.on {
    background: var(--brand);
    border-color: var(--brand);
    color: var(--on-brand);
    font-weight: 600;
  }
}

.carousel:hover .nav,
.nav:focus-visible {
  opacity: 1;
}

@media (max-width: 860px) {
  .carousel {
    height: auto;
    min-height: 0;
    aspect-ratio: 16 / 10;
  }

  .slide-copy {
    max-width: 82%;

    p {
      display: none;
    }
  }

  .btn {
    height: 36px;
    padding: 0 16px;
    font-size: 13px;
  }
}
</style>
