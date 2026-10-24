<script setup lang="ts">
import { ref, watch } from 'vue';
import { listFavorites, setFavorite, type Favorite, type TargetType } from '@/api/community';
import { errorMessage } from '@/api/http';
const type = ref<TargetType>('product'), page = ref(1), total = ref(0), rows = ref<Favorite[]>([]);
const loading = ref(false), error = ref(''), busy = ref('');
let sequence = 0;
async function load() {
  const current = ++sequence; loading.value = true; error.value = '';
  try { const result = await listFavorites(type.value, page.value); if (current === sequence) { rows.value = result.records; total.value = result.total; } }
  catch (e) { if (current === sequence) { error.value = errorMessage(e); rows.value = []; } }
  finally { if (current === sequence) loading.value = false; }
}
watch(type, () => { if (page.value !== 1) page.value = 1; else void load(); });
watch(page, load); void load();
async function remove(row: Favorite) {
  if (busy.value) return; busy.value = row.id;
  try { await setFavorite(row.targetType, row.targetId, false); await load(); }
  catch (e) { error.value = errorMessage(e); } finally { busy.value = ''; }
}
</script>
<template>
  <section class="favorites-live"><h1>我的收藏</h1><nav class="actions"><button v-for="(label,key) in { product: '商品', post: '帖子', shop: '店铺' }" :key="key" class="btn ghost" :aria-pressed="type === key" @click="type = key">{{ label }}</button></nav><p v-if="error" role="alert">{{ error }} <button class="btn ghost sm" @click="load">重试</button></p><p v-if="loading" role="status">正在加载收藏…</p><p v-else-if="!rows.length && !error" class="card item">暂无收藏。</p><article v-for="row in rows" v-else :key="row.id" class="card item"><img v-if="row.mainImageFileId && row.mainImageFileId !== '0'" :src="`/api/v1/shop/media/${row.mainImageFileId}`" alt="" /><div><RouterLink :to="row.url"><h2>{{ row.title }}</h2></RouterLink><p>{{ row.createdAt }}</p><p v-if="row.offShelf">已失效或暂不可用</p><p v-else-if="row.currentPrice">当前 ¥{{ row.currentPrice }} · 收藏时 ¥{{ row.priceSnapshot }}</p><p v-if="row.favoritedPrice && row.priceSnapshot && Number(row.favoritedPrice) < Number(row.priceSnapshot)">收藏后观察到更低价：¥{{ row.favoritedPrice }}</p></div><button class="btn ghost sm" :disabled="!!busy" @click="remove(row)">取消收藏</button></article><nav class="actions"><button class="btn ghost sm" :disabled="page <= 1 || loading" @click="page--">上一页</button><span>第 {{ page }} 页 · 共 {{ total }} 条</span><button class="btn ghost sm" :disabled="page * 20 >= total || loading" @click="page++">下一页</button></nav></section>
</template>
<style scoped lang="scss">.favorites-live{display:grid;gap:18px}.actions,.item{display:flex;gap:16px;align-items:center;flex-wrap:wrap}.item{padding:20px}.item div{flex:1;min-width:160px}.item img{width:90px;height:90px;object-fit:cover;border-radius:8px}h2{font-size:18px}.item p{color:var(--ink-3);margin-top:6px}</style>
