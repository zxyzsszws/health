<script setup lang="ts">
import { ref, watch } from 'vue';
import { listFavorites, setFavorite, type Favorite, type TargetType } from '@/api/community';
import { errorMessage } from '@/api/http';
import { dateTime } from '@/utils/format';

/** 我的收藏（§4.5 community 的 post / product / shop 三种类型）。 */
const TABS: { key: TargetType; label: string; empty: string }[] = [
  { key: 'product', label: '商品', empty: '还没有收藏商品，可在商品详情页点击星标。' },
  { key: 'post', label: '帖子', empty: '还没有收藏帖子，可在社区帖子底部收藏。' },
  { key: 'shop', label: '店铺', empty: '还没有收藏店铺，可在店铺页点击收藏。' },
];

const type = ref<TargetType>('product');
const page = ref(1);
const total = ref(0);
const rows = ref<Favorite[]>([]);
const loading = ref(false);
const error = ref('');
const busy = ref('');
let sequence = 0;

const emptyText = () => TABS.find((tab) => tab.key === type.value)?.empty ?? '暂无收藏。';

async function load() {
  const current = ++sequence;
  loading.value = true;
  error.value = '';
  try {
    const result = await listFavorites(type.value, page.value);
    if (current !== sequence) return;
    rows.value = result.records;
    total.value = result.total;
  } catch (e) {
    if (current !== sequence) return;
    error.value = errorMessage(e);
    rows.value = [];
    total.value = 0;
  } finally {
    if (current === sequence) loading.value = false;
  }
}

function pick(next: TargetType) {
  if (type.value === next) return;
  // type 的 watcher 负责发请求；这里先把页码复位，避免停在上一个类型的末页。
  page.value = 1;
  type.value = next;
}

function changePage(next: number) {
  page.value = next;
  void load();
}

async function remove(row: Favorite) {
  if (busy.value) return;
  busy.value = row.id;
  error.value = '';
  try {
    await setFavorite(row.targetType, row.targetId, false);
    // 删掉当前页最后一条时回退一页，避免停在空页
    if (rows.value.length === 1 && page.value > 1) page.value -= 1;
    await load();
  } catch (e) {
    error.value = errorMessage(e);
  } finally {
    busy.value = '';
  }
}

watch(type, load, { immediate: true });</script>

<template>
  <section class="favorites-live">
    <header>
      <h1>我的收藏</h1>
      <p>收藏时保存的售价仅作对比；下架或已删除的目标会保留一条失效记录，可手动取消收藏。</p>
    </header>

    <nav class="tabs" aria-label="收藏类型">
      <button
        v-for="tab in TABS"
        :key="tab.key"
        class="btn ghost"
        type="button"
        :aria-pressed="type === tab.key"
        @click="pick(tab.key)"
      >
        {{ tab.label }}
      </button>
    </nav>

    <p v-if="error" role="alert">
      {{ error }}
      <button class="btn ghost sm" type="button" @click="load">重试</button>
    </p>
    <p v-if="loading" role="status">正在加载收藏…</p>
    <p v-else-if="!rows.length && !error" class="card item empty">{{ emptyText() }}</p>

    <article v-for="row in rows" v-else :key="row.id" class="card item">
      <img
        v-if="row.mainImageFileId && row.mainImageFileId !== '0'"
        :src="`/api/v1/shop/media/${row.mainImageFileId}`"
        alt=""
      />
      <div class="meta">
        <RouterLink :to="row.url"><h2>{{ row.title }}</h2></RouterLink>
        <p>收藏于 {{ dateTime(row.createdAt) }}</p>
        <p v-if="row.offShelf" class="off">已失效或暂不可用</p>
        <p v-else-if="row.currentPrice">当前 ¥{{ row.currentPrice }} · 收藏时 ¥{{ row.priceSnapshot }}</p>
        <p v-if="row.favoritedPrice && row.priceSnapshot && Number(row.favoritedPrice) < Number(row.priceSnapshot)">
          收藏后出现过更低价：¥{{ row.favoritedPrice }}
        </p>
      </div>
      <button class="btn ghost sm" type="button" :disabled="!!busy" @click="remove(row)">
        {{ busy === row.id ? '正在取消…' : '取消收藏' }}
      </button>
    </article>

    <nav class="pager" aria-label="分页">
      <button class="btn ghost sm" type="button" :disabled="page <= 1 || loading" @click="changePage(page - 1)">上一页</button>
      <span>第 {{ page }} 页 · 共 {{ total }} 条</span>
      <button class="btn ghost sm" type="button" :disabled="page * 20 >= total || loading" @click="changePage(page + 1)">下一页</button>
    </nav>
  </section>
</template>

<style scoped lang="scss">
.favorites-live {
  display: grid;
  gap: 18px;
}

header p,
.item p,
.pager span {
  color: var(--ink-3);
  font-size: 13px;
  line-height: 1.8;
}

.tabs,
.item,
.pager {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 14px;
}

.item {
  padding: 20px;
}

.item img {
  width: 90px;
  height: 90px;
  border-radius: 8px;
  object-fit: cover;
}

.meta {
  flex: 1;
  min-width: 180px;
}

h2 {
  font-size: 18px;
  overflow-wrap: anywhere;
}

.off {
  color: var(--trade);
}

.empty {
  display: block;
}
</style>
