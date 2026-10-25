<script setup lang="ts">
import { computed, ref, watch } from 'vue';
import { useRoute, useRouter } from 'vue-router';
import * as api from '@/api/community';
import { ApiError, errorMessage } from '@/api/http';
import { useUserStore } from '@/stores/user';
import CommunityMarkdown from '@/components/CommunityMarkdown.vue';
import CommunityComment from '@/components/CommunityComment.vue';
import { confirmAction } from '@/composables/useConfirm';
const route = useRoute(), router = useRouter(), user = useUserStore();
const id = computed(() => String(route.params.id));
const post = ref<api.PostDetail | null>(null), comments = ref<api.Comment[]>([]);
const page = ref(1), total = ref(0), loading = ref(false), busy = ref(false), error = ref(''), missing = ref(false);
const draft = ref(''), parentId = ref(''), expert = ref(false), title = ref(''), organization = ref('');
const owner = computed(() => user.profile?.id === post.value?.author.userId);
let generation = 0;
async function load() {
  const current = ++generation; loading.value = true; error.value = ''; missing.value = false;
  try {
    const [detail, list] = await Promise.all([api.getPost(id.value), api.listComments(id.value, page.value)]);
    if (current !== generation) return;
    post.value = detail; comments.value = list.records; total.value = list.total;
  } catch (e) { if (current === generation) { error.value = errorMessage(e); missing.value = e instanceof ApiError && e.code === 4001; post.value = null; } }
  finally { if (current === generation) loading.value = false; }
}
watch(id, () => { page.value = 1; draft.value = ''; parentId.value = ''; void load(); }, { immediate: true });
async function act(action: () => Promise<unknown>) {
  if (!user.loggedIn) { await router.push({ path: '/login', query: { redirect: route.fullPath } }); return; }
  if (busy.value) return; busy.value = true; error.value = '';
  try { await action(); await load(); } catch (e) { error.value = errorMessage(e); }
  finally { busy.value = false; }
}
function canDelete(c: api.Comment) { return owner.value || user.profile?.id === c.author.userId; }
async function submit() {
  await act(async () => {
    await api.createComment(id.value, { content: draft.value, parentId: parentId.value || undefined,
      role: expert.value && !parentId.value ? 'expert' : 'user', expertTitle: title.value, organization: organization.value });
    draft.value = ''; parentId.value = '';
  });
}
async function removePost() {
  const ok = await confirmAction({
    title: '删除这篇帖子？',
    body: post.value?.title ?? '',
    detail: '帖子正文、评论与点赞记录会一并删除，且不可恢复。',
    confirmText: '删除帖子',
    danger: true,
  });
  if (!ok) return;
  await act(async () => { await api.deletePost(id.value); await router.push('/community'); });
}

async function removeComment(comment: api.Comment) {
  const ok = await confirmAction({
    title: comment.parentId ? '删除这条回复？' : '删除这条评论？',
    body: comment.content.length > 60 ? `${comment.content.slice(0, 60)}…` : comment.content,
    detail: '删除后不可恢复，楼层内其他内容不受影响。',
    confirmText: '删除',
    danger: true,
  });
  if (!ok) return;
  await act(() => api.deleteComment(comment.id));
}
</script>

<template>
  <main class="container detail-live">
    <RouterLink to="/community">← 返回社区</RouterLink>
    <p v-if="error" role="alert">{{ error }} <button v-if="!missing" class="btn ghost sm" @click="load">重试</button></p>
    <p v-if="loading" role="status">正在加载…</p>
    <section v-if="post" class="card article">
      <header><span>{{ post.author.name }} · {{ post.author.tag }} · {{ post.createdAt }}</span><span class="chip">{{ post.type === 'qa' ? '问答' : '分享' }}</span></header>
      <h1>{{ post.title }}</h1><p class="muted">{{ post.topicName }} · 浏览 {{ post.viewCount }} · 评论 {{ post.commentCount }}</p>
      <CommunityMarkdown :content="post.content" />
      <p><span v-for="tag in post.tagNames" :key="tag" class="chip">{{ tag }}</span></p>
      <p class="muted">本文为个人观察，不构成诊断或用药建议。</p>
      <footer><button class="btn ghost" :disabled="busy" :aria-pressed="post.liked" @click="act(() => api.setLike('post', id, !post!.liked))">{{ post.liked ? '取消点赞' : '点赞' }} {{ post.likeCount }}</button><button class="btn ghost" :disabled="busy" :aria-pressed="post.favorited" @click="act(() => api.setFavorite('post', id, !post!.favorited))">{{ post.favorited ? '取消收藏' : '收藏' }} {{ post.favoriteCount }}</button><button v-if="owner" class="btn ghost" :disabled="busy" @click="removePost">删除帖子</button></footer>
      <section v-if="post.relatedProducts.length"><h2>关联商品</h2><div class="products"><article v-for="p in post.relatedProducts" :key="p.productId" class="product"><img v-if="p.mainImageFileId && p.mainImageFileId !== '0'" :src="`/api/v1/shop/media/${p.mainImageFileId}`" :alt="p.imageAlt || p.name" /><RouterLink :to="`/shop/product/${p.productId}`">{{ p.name }}</RouterLink><span>{{ p.offShelf ? '已下架或暂不可用' : `¥${p.price}` }}</span><small>{{ p.remark }}</small></article></div></section>
      <section v-if="post.answers.length"><h2>专家回答</h2><p v-for="a in post.answers" :key="a.id">{{ a.accepted ? '✓ 已采纳 · ' : '' }}{{ a.author.name }}：{{ a.content }}</p></section>
    </section>
    <section v-if="post" class="card article"><h2>评论与回答</h2>
      <p v-if="!comments.length">暂无评论。</p>
      <CommunityComment v-for="c in comments" :key="c.id" :comment="c" :can-delete="canDelete(c)" :can-accept="owner" :logged-in="user.loggedIn" :busy="busy" @like="act(() => api.setLike('comment', c.id, !c.liked))" @remove="removeComment(c)" @accept="act(() => api.acceptComment(c.id, !c.accepted))" @reply="parentId = c.id; expert = false">
        <div class="children"><CommunityComment v-for="child in c.children" :key="child.id" :comment="child" :can-delete="canDelete(child)" :can-accept="false" :logged-in="user.loggedIn" :busy="busy" @like="act(() => api.setLike('comment', child.id, !child.liked))" @remove="removeComment(child)" /></div>
      </CommunityComment>
      <nav class="actions"><button class="btn ghost sm" :disabled="page <= 1 || loading" @click="page--; load()">上一页</button><span>第 {{ page }} 页 · {{ total }} 层</span><button class="btn ghost sm" :disabled="page * 20 >= total || loading" @click="page++; load()">下一页</button></nav>
      <form v-if="user.loggedIn" @submit.prevent="submit"><p v-if="parentId">回复第 {{ comments.find(c => c.id === parentId)?.floorNo }} 楼 <button class="btn ghost sm" type="button" @click="parentId = ''">取消回复</button></p><label>评论内容（最多 300 字）<textarea v-model="draft" maxlength="300" rows="4" required></textarea></label><label v-if="post.type === 'qa' && !parentId && user.hasPermission('community:comment:expert')"><input v-model="expert" type="checkbox" /> 以专家身份回答</label><template v-if="expert && !parentId"><label>职称<input v-model="title" maxlength="64" /></label><label>机构<input v-model="organization" maxlength="128" /></label></template><button class="btn primary" :disabled="busy || !draft.trim()">发表评论</button></form>
      <RouterLink v-else :to="{ path: '/login', query: { redirect: route.fullPath } }">登录后评论</RouterLink>
    </section>
  </main>
</template>

<style scoped lang="scss">
.detail-live{max-width:1000px;display:grid;gap:18px}.article{padding:24px;display:grid;gap:18px}header,footer,.actions{display:flex;gap:14px;align-items:center;flex-wrap:wrap}h1{font-size:26px;overflow-wrap:anywhere}h2{font-size:20px}.muted,small{color:var(--ink-3)}.children{margin-left:24px}form,label{display:grid;gap:10px}form{gap:16px}textarea,input:not([type=checkbox]){padding:12px;border:1px solid var(--line);border-radius:8px;background:var(--surface);color:inherit}textarea{width:100%;resize:vertical}.products{display:flex;gap:16px;flex-wrap:wrap}.product{display:grid;gap:8px;width:220px}.product img{width:100%;aspect-ratio:1;object-fit:cover;border-radius:8px}
</style>
