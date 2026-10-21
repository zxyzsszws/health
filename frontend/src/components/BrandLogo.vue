<script setup lang="ts">
const props = withDefaults(defineProps<{ size?: number }>(), { size: 40 });
</script>

<template>
  <svg
    class="mark"
    :width="size"
    :height="size"
    viewBox="0 0 32 32"
    fill="none"
    stroke="currentColor"
    stroke-linecap="round"
    stroke-linejoin="round"
    aria-hidden="true"
  >
    <path d="M3.6 13 L16 4.6 L28.4 13" stroke-width="2.7" />
    <path d="M11 16.4 V23.4" stroke-width="2.7" />
    <path d="M16 14.6 V23.4" stroke-width="2.7" />
    <path d="M21 17.6 V23.4" stroke-width="2.7" />
    <path
      d="M3.4 28 Q5.9 25.7 8.4 28 Q10.9 30.3 13.4 28 Q15.9 25.7 18.4 28 Q20.9 30.3 23.4 28 Q25.9 25.7 28.4 28"
      stroke-width="2.2"
    />
  </svg>
</template>

<style scoped>
.mark {
  display: block;
  flex: none;
}
</style>
