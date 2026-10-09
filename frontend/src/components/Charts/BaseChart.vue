<script setup lang="ts">
import { onBeforeUnmount, onMounted, ref, watch } from 'vue';
import * as echarts from 'echarts/core';
import { LineChart, RadarChart } from 'echarts/charts';
import {
  GridComponent,
  LegendComponent,
  MarkLineComponent,
  TooltipComponent,
} from 'echarts/components';
import { CanvasRenderer } from 'echarts/renderers';
import { useUserStore } from '@/stores/user';

echarts.use([
  LineChart,
  RadarChart,
  GridComponent,
  LegendComponent,
  MarkLineComponent,
  TooltipComponent,
  CanvasRenderer,
]);

const props = defineProps<{ option: Record<string, unknown>; height?: string }>();
const user = useUserStore();
const el = ref<HTMLElement | null>(null);
let chart: echarts.ECharts | null = null;
let ro: ResizeObserver | null = null;

function render() {
  if (!el.value) return;
  chart?.setOption(props.option, true);
}

onMounted(() => {
  if (!el.value) return;
  chart = echarts.init(el.value, undefined, { renderer: 'canvas' });
  render();
  ro = new ResizeObserver(() => chart?.resize());
  ro.observe(el.value);
});

onBeforeUnmount(() => {
  ro?.disconnect();
  chart?.dispose();
  chart = null;
});

watch(() => props.option, render, { deep: true });
watch(
  () => user.theme,
  () => {
    chart?.dispose();
    chart = null;
    if (el.value) {
      chart = echarts.init(el.value);
      render();
    }
  }
);
</script>

<template>
  <div ref="el" class="chart" :style="{ height: height || '260px' }" role="img" aria-label="健康数据图表"></div>
</template>

<style scoped>
.chart {
  width: 100%;
}
</style>
