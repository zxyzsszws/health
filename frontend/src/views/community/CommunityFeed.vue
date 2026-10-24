<script setup lang="ts">
import { ref, watch } from 'vue';
import { useRouter } from 'vue-router';
import { listPosts, listTopics, myPosts, setLike, type Post, type Topic, type Mine } from '@/api/community';
import { errorMessage } from '@/api/http';
import { useUserStore } from '@/stores/user';
const user = useUserStore();
const router = useRouter();
const topics = ref<Topic[]>([]), posts = ref<(Post | Mine)[]>([]);
const topicId = ref(''), type = ref(''), sortBy = ref('latest'), mine = ref(false), page = ref(1), total = ref(0);
const loading = ref(false), error = ref(''), busy = ref('');
let request = 0;
async function load() {
  const current = ++request; loading.value = true; error.value = '';
  try {
    const result = mine.value ? await myPosts({ page: page.value }) : await listPosts({ page: page.value, topicId: topicId.value || undefined, type: type.value || undefined, sortBy: sortBy.value });
    if (request !== current) return;
    posts.value = result.records; total.value = result.total;
  } catch (e) { if (current === request) { error.value = errorMessage(e); posts.value = []; } }
  finally { if (current === request) loading.value = false; }
}
watch([topicId, type, sortBy, mine], () => { if (page.value !== 1) page.value = 1; else void load(); });
watch(page, load);
void listTopics().then(result => topics.value = result).catch(e => error.value = errorMessage(e));
void load();
async function like(post: Post) {
  if (!user.loggedIn) { await router.push('/login?redirect=/community'); return; }
  if (busy.value) return; busy.value = post.id;
  try { await setLike('post', post.id, !post.liked); post.likeCount += post.liked ? -1 : 1; post.liked = !post.liked; }
  catch (e) { error.value = errorMessage(e); } finally { busy.value = ''; }
}
</script>

<template>
  <main class="container community-live">
    <header class="head"><div><h1>养生社区</h1><p>经验分享与真实提问；个人观察不构成医疗建议。</p></div><RouterLink class="btn primary" to="/community/compose">发布帖子</RouterLink></header>
    <div class="filters card">
      <label>话题 <select v-model="topicId" :disabled="mine"><option value="">全部</option><option v-for="t in topics" :key="t.id" :value="t.id">{{ t.name }}</option></select></label>
      <label>类型 <select v-model="type" :disabled="mine"><option value="">全部</option><option value="share">经验分享</option><option value="qa">问答</option></select></label>
      <label>排序 <select v-model="sortBy" :disabled="mine"><option value="latest">最新</option><option value="hot">热门</option></select></label>
      <label v-if="user.loggedIn"><input v-model="mine" type="checkbox" /> 我的帖子</label>
    </div>
    <p v-if="error" role="alert">{{ error }} <button class="btn ghost sm" @click="load">重试</button></p>
    <p v-if="loading" role="status">正在加载帖子…</p>
    <p v-else-if="!posts.length && !error" class="card empty">暂无帖子，欢迎记录你的观察。</p>
    <article v-for="post in posts" v-else :key="post.id" class="card post">
      <header><img v-if="post.author.avatarUrl" class="avatar" :src="post.author.avatarUrl" alt="" /><span v-else class="avatar">{{ post.author.name.slice(0, 1) }}</span><span>{{ post.author.name }} <small>{{ post.author.tag }}</small><br /><small>{{ post.createdAt }} · {{ post.topicName }}</small></span><span class="chip">{{ post.type === 'qa' ? '问答' : '分享' }}</span></header>
      <h2><RouterLink :to="`/community/post/${post.id}`">{{ post.title }}</RouterLink></h2><p>{{ post.summary }}</p>
      <p v-if="'auditStatus' in post">状态：{{ post.status }} / {{ post.auditStatus }} <span>{{ post.auditReason }}</span></p>
      <footer><button class="btn ghost sm" :disabled="!!busy" :aria-pressed="post.liked" @click="like(post)">{{ post.liked ? '取消点赞' : '点赞' }} {{ post.likeCount }}</button><RouterLink :to="`/community/post/${post.id}`">评论 {{ post.commentCount }}</RouterLink><span v-if="post.answeredCount != null">专家回答 {{ post.answeredCount }}</span></footer>
    </article>
    <nav class="pager" aria-label="分页"><button class="btn ghost sm" :disabled="page <= 1 || loading" @click="page--">上一页</button><span>第 {{ page }} 页 · 共 {{ total }} 条</span><button class="btn ghost sm" :disabled="page * 20 >= total || loading" @click="page++">下一页</button></nav>
  </main>
</template>

<style scoped lang="scss">
.community-live { display:grid; gap:18px; max-width:1000px; }
.head,.filters,.post header,.post footer,.pager { display:flex; gap:16px; align-items:center; flex-wrap:wrap; }
.head { justify-content:space-between; } .head p,small { color:var(--ink-3); } .filters,.post,.empty { padding:20px; }
.post { display:grid; gap:14px; } .post h2 { font-size:20px; } .post p { white-space:pre-wrap; overflow-wrap:anywhere; }
.avatar { width:40px; height:40px; border-radius:50%; object-fit:cover; background:var(--surface-2); display:grid; place-items:center; }
.pager { justify-content:center; } select { padding:8px; border:1px solid var(--line); border-radius:6px; background:var(--surface); color:inherit; }
</style>
