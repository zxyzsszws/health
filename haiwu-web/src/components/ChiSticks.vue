<script setup lang="ts">
import { computed } from 'vue'

const props = withDefaults(
  defineProps<{
    total?: number
    filled: number
    stickH?: number
    gap?: number
    color?: string
    label?: string
    animate?: boolean
  }>(),
  { total: 10, stickH: 26, gap: 4, color: 'var(--ink)', animate: true },
)

const sticks = computed(() =>
  Array.from({ length: props.total }, (_, i) => ({
    on: i < props.filled,
    delay: i * 0.035,
  })),
)

const w = computed(() => props.total * (6 + props.gap) - props.gap)
</script>

<template>
  <span class="chi-sticks" :aria-label="label ? `${label}：${filled}/${total}` : undefined">
    <svg :width="w" :height="stickH + 6" :viewBox="`0 0 ${w} ${stickH + 6}`" role="img">
      <g v-for="(s, i) in sticks" :key="i">
        <rect
          :x="i * (6 + gap)"
          y="3"
          width="6"
          :height="stickH"
          rx="1.5"
          :class="['stick', { on: s.on, anim: animate }]"
          :style="
            s.on
              ? { fill: color, animationDelay: s.delay + 's' }
              : {}
          "
        />
      </g>
      <rect
        v-if="filled > 2"
        class="band"
        :x="0"
        :y="stickH / 2"
        :width="filled * (6 + gap) - gap"
        height="3"
        rx="1.5"
      />
    </svg>
  </span>
</template>

<style scoped lang="scss">
.chi-sticks {
  display: inline-flex;
  align-items: center;
}

.stick {
  fill: rgba(18, 58, 60, 0.13);

  &.anim.on {
    animation: rise 0.35s cubic-bezier(0.22, 1, 0.36, 1) both;
    transform-origin: bottom;
  }
}

.band {
  fill: rgba(18, 58, 60, 0.35);
  opacity: 0.5;
}

@keyframes rise {
  from {
    transform: scaleY(0);
    opacity: 0;
  }
  to {
    transform: scaleY(1);
    opacity: 1;
  }
}
</style>
