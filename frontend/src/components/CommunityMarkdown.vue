<script setup lang="ts">
import { computed } from 'vue';
const props = defineProps<{ content: string }>();
type Block = { type: 'paragraph' | 'heading' | 'table' | 'code'; text: string; head?: string[]; rows?: string[][] };
// 有意限制为安全 Markdown 子集：所有内容经 Vue 文本插值，不执行 HTML、脚本或外链。
const blocks = computed(() => {
  const lines = props.content.replace(/\r/g, '').split('\n');
  const result: Block[] = [];
  const cells = (line: string) => line.trim().replace(/^\|/, '').replace(/\|$/, '').split('|').map(s => s.trim());
  for (let i = 0; i < lines.length;) {
    const line = lines[i] ?? '';
    if (!line.trim()) { i++; continue; }
    if (line.startsWith('```')) {
      const text: string[] = []; i++;
      while (i < lines.length && !lines[i]!.startsWith('```')) text.push(lines[i++]!);
      i++; result.push({ type: 'code', text: text.join('\n') }); continue;
    }
    if (/^#{1,6}\s/.test(line)) { result.push({ type: 'heading', text: line.replace(/^#{1,6}\s+/, '') }); i++; continue; }
    if (line.includes('|') && /^\s*\|?\s*:?-{3,}/.test(lines[i + 1] ?? '')) {
      const head = cells(line), rows: string[][] = []; i += 2;
      while (i < lines.length && lines[i]!.includes('|') && lines[i]!.trim()) rows.push(cells(lines[i++]!));
      result.push({ type: 'table', text: '', head, rows }); continue;
    }
    const text: string[] = [line]; i++;
    while (i < lines.length && lines[i]!.trim() && !/^#{1,6}\s|^```/.test(lines[i]!)) text.push(lines[i++]!);
    result.push({ type: 'paragraph', text: text.join('\n') });
  }
  return result;
});
</script>
<template><div class="markdown"><template v-for="(block, i) in blocks" :key="i"><h2 v-if="block.type === 'heading'">{{ block.text }}</h2><pre v-else-if="block.type === 'code'"><code>{{ block.text }}</code></pre><div v-else-if="block.type === 'table'" class="table"><table><thead><tr><th v-for="(cell,j) in block.head" :key="j">{{ cell }}</th></tr></thead><tbody><tr v-for="(row,j) in block.rows" :key="j"><td v-for="(cell,k) in row" :key="k">{{ cell }}</td></tr></tbody></table></div><p v-else>{{ block.text }}</p></template></div></template>
<style scoped lang="scss">.markdown{display:grid;gap:16px;overflow-wrap:anywhere;line-height:1.85}p,pre{white-space:pre-wrap}h2{font-size:20px}.table{overflow-x:auto}table{border-collapse:collapse;width:100%}td,th{padding:10px;border:1px solid var(--line);text-align:left}pre{padding:16px;background:var(--surface-2);border-radius:8px}</style>
