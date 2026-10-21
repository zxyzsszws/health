<script setup lang="ts">
withDefaults(
  defineProps<{
    size?: number
    teethMarks?: boolean
    coating?: boolean
  }>(),
  { size: 150, teethMarks: true, coating: true },
)
</script>

<template>
  <svg
    :width="size"
    :height="(size * 140) / 120"
    viewBox="0 0 120 140"
    role="img"
    aria-label="舌象示意图"
  >
    <!-- 舌体：根部宽、舌尖略尖 -->
    <path
      d="M60 14 C 90 14 100 32 100 56 C 100 94 84 128 60 132 C 36 128 20 94 20 56 C 20 32 30 14 60 14 Z"
      fill="#e7bfb6"
      stroke="rgba(18,58,60,0.22)"
      stroke-width="1.5"
    />
    <!-- 齿痕：两侧浅弧 -->
    <template v-if="teethMarks">
      <ellipse cx="24" cy="52" rx="4.5" ry="7" fill="rgba(255,255,255,0.5)" />
      <ellipse cx="22" cy="72" rx="4.5" ry="7" fill="rgba(255,255,255,0.5)" />
      <ellipse cx="25" cy="92" rx="4" ry="6.5" fill="rgba(255,255,255,0.45)" />
      <ellipse cx="96" cy="52" rx="4.5" ry="7" fill="rgba(255,255,255,0.5)" />
      <ellipse cx="98" cy="72" rx="4.5" ry="7" fill="rgba(255,255,255,0.5)" />
      <ellipse cx="95" cy="92" rx="4" ry="6.5" fill="rgba(255,255,255,0.45)" />
    </template>
    <!-- 薄白苔：中部柔白 -->
    <ellipse
      v-if="coating"
      cx="60"
      cy="66"
      rx="30"
      ry="36"
      fill="rgba(255,255,255,0.4)"
    />
    <!-- 正中沟 -->
    <path
      d="M60 30 C 61 58 61 88 60 114"
      stroke="#c08b7f"
      stroke-width="3"
      stroke-linecap="round"
      fill="none"
      opacity="0.6"
    />
    <!-- 舌尖血色 -->
    <path
      d="M42 112 C 50 126 70 126 78 112 C 68 118 52 118 42 112 Z"
      fill="#d69a8e"
      opacity="0.55"
    />
  </svg>
</template>
