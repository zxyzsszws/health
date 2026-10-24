<script setup lang="ts">
import { computed, ref } from 'vue';
import { useRouter } from 'vue-router';
import { constitutionTags, listTopics, type Topic } from '@/api/community';
import { errorMessage } from '@/api/http';
import { useCommunityStore } from '@/stores/community';
import { useConfigStore } from '@/stores/config';
const store = useCommunityStore(), config = useConfigStore(), router = useRouter();
const topics = ref<Topic[]>([]), error = ref(''), tagInput = ref(''), productIds = ref('');
const tagMax = computed(() => config.config.communityTagMax);
void config.ensureLoaded();
void listTopics().then(result => topics.value = result).catch(e => error.value = errorMessage(e));
async function submit() {
  error.value = '';
  const tags = tagInput.value.split(/[,，]/).map(s => s.trim()).filter(Boolean);
  const ids = productIds.value.split(/[,，]/).map(s => s.trim()).filter(Boolean);
  if (tags.length > tagMax.value || tags.some(t => [...t].length > 8)) { error.value = `标签最多 ${tagMax.value} 个，每个最多 8 字`; return; }
  if (ids.length > 3 || ids.some(id => !/^[1-9]\d*$/.test(id))) { error.value = '关联商品最多 3 个，请填写真实数字 ID'; return; }
  store.form.tagNames = tags;
  store.form.relatedProducts = ids.map(productId => ({ productId }));
  const id = await store.publish();
  if (id) await router.push(`/community/post/${id}`);
}
</script>

<template>
  <main class="container compose-live">
    <RouterLink to="/community">← 返回社区</RouterLink><h1>发布帖子</h1>
    <p>写下条件、观察与持续时间，不作诊断或疗效承诺。社区配图与人工审核队列尚未开放。</p>
    <p v-if="error" role="alert">{{ error }}</p>
    <form class="card" @submit.prevent="submit">
      <label>类型<select v-model="store.form.type"><option value="share">经验分享</option><option value="qa">真实提问</option></select></label>
      <label>标题（6–40 字）<input v-model="store.form.title" required minlength="6" maxlength="40" /></label>
      <label>正文（20–1000 字，支持 Markdown 段落、标题和表格）<textarea v-model="store.form.content" required minlength="20" maxlength="1000" rows="10"></textarea></label>
      <label>话题<select v-model="store.form.topicId" required><option value="" disabled>请选择话题</option><option v-for="t in topics" :key="t.id" :value="t.id">{{ t.name }}</option></select></label>
      <label>体质标签（可选）<select v-model="store.form.constitution"><option value="">不展示</option><option v-for="tag in constitutionTags" :key="tag">{{ tag }}</option></select></label>
      <label>自定义标签（逗号分隔，最多 {{ tagMax }} 个）<input v-model="tagInput" placeholder="测量记录,运动观察" /></label>
      <label>关联商品 ID（可选，逗号分隔，最多 3 个）<input v-model="productIds" placeholder="填写商城商品链接中的数字 ID" /></label>
      <label class="disclose"><input v-model="store.form.disclosed" type="checkbox" required /> 我确认内容为个人观察，不构成诊断或用药建议。</label>
      <div v-if="store.auditError" role="alert"><p>{{ store.auditError }}</p><p v-if="store.hitWords.length">命中词：{{ store.hitWords.join('、') }}</p></div>
      <button class="btn primary" :disabled="store.invalid || store.publishing || !topics.length">{{ store.publishing ? '正在发布…' : '确认发布' }}</button>
    </form>
  </main>
</template>

<style scoped lang="scss">
.compose-live { max-width:900px; display:grid; gap:16px; } form { padding:24px; display:grid; gap:20px; }
label { display:grid; gap:8px; } input,textarea,select { width:100%; border:1px solid var(--line); border-radius:8px; padding:12px; background:var(--surface); color:inherit; }
.disclose { display:flex; align-items:center; } .disclose input { width:auto; } textarea { resize:vertical; }
</style>
