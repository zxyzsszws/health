<script setup lang="ts">
import { computed, nextTick, onBeforeUnmount, onMounted, ref, watch } from 'vue';
import { useRoute } from 'vue-router';
import Icon from '@/components/Icon.vue';
import ProductCard from '@/components/ProductCard.vue';
import { commentsFor, communityGuide, expertAnswers, topics, type Comment } from '@/api/community';
import { findListing, findProduct } from '@/api/shop';
import type { Product } from '@/types/shop';
import { useCommunityStore } from '@/stores/community';
import { useReveal } from '@/composables/useReveal';
import { compactCount } from '@/utils/format';

useReveal();

const store = useCommunityStore();
const route = useRoute();
const id = computed(() => String(route.params.id ?? ''));
const post = computed(() => store.detailFor(id.value));
const crumbTitle = computed(() => {
  const t = post.value?.title ?? '';
  return t.length > 20 ? `${t.slice(0, 20)}…` : t;
});

/* related 里含长尾 SKU，主推列表取不到时回退到全部 listing */
function toProduct(pid: string): Product | undefined {
  try {
    return findProduct(pid);
  } catch {
    return findListing(pid);
  }
}
const relatedProducts = computed(() =>
  (post.value?.related ?? []).map(toProduct).filter((p): p is Product => Boolean(p)).slice(0, 2)
);
const sameTopic = computed(() =>
  store.allPosts.filter((p) => p.topic === post.value?.topic && p.id !== post.value?.id).slice(0, 2)
);
const hotTopics = computed(() => topics.filter((t) => t.name !== '全部').slice(0, 5));
const answers = computed(() => [...expertAnswers].sort((a, b) => Number(b.accepted) - Number(a.accepted)));

const followed = ref(false);
const liked = ref(false);
const faved = ref(false);
const helped = ref<Record<string, boolean>>({});
const cLiked = ref<Record<string, boolean>>({});
const likeTotal = computed(() => (post.value ? post.value.likes + (liked.value ? 1 : 0) : 0));
const favTotal = computed(() => (post.value ? post.value.favCount + (faved.value ? 1 : 0) : 0));

const pool = ref<Comment[]>([]);
const mine = ref<Comment[]>([]);
const nested = ref<Record<string, { author: string; content: string }[]>>({});
const rOpen = ref<Record<string, boolean>>({});
const rText = ref<Record<string, string>>({});
const draft = ref('');
const cErr = ref(false);
const cOk = ref(false);
const taEl = ref<HTMLTextAreaElement | null>(null);
let seq = 0;

const comments = computed(() => [...mine.value, ...pool.value]);

function roleOf(c: Comment): Comment['role'] {
  if (c.role) return c.role;
  return post.value && c.author.name === post.value.author.name ? 'author' : undefined;
}
function childrenOf(c: Comment) {
  return [...(c.children ?? []), ...(nested.value[c.id] ?? [])];
}
function cCount(c: Comment) {
  return c.likes + (cLiked.value[c.id] ? 1 : 0);
}
function autosize() {
  const el = taEl.value;
  if (!el) return;
  el.style.height = 'auto';
  el.style.height = `${Math.min(el.scrollHeight, 126)}px`;
}
function publish() {
  if (!draft.value.trim()) {
    cErr.value = true;
    cOk.value = false;
    return;
  }
  seq += 1;
  mine.value = [
    { id: `${id.value}-me${seq}`, author: { name: '我', initials: '我', tag: '本账号' }, date: '刚刚', content: draft.value.trim(), likes: 0, floor: 0 },
    ...mine.value,
  ];
  draft.value = '';
  cErr.value = false;
  cOk.value = true;
  nextTick(autosize);
}
function publishReply(targetId: string) {
  const text = (rText.value[targetId] ?? '').trim();
  if (!text) return;
  nested.value = { ...nested.value, [targetId]: [...(nested.value[targetId] ?? []), { author: '我', content: text }] };
  rText.value = { ...rText.value, [targetId]: '' };
  rOpen.value = { ...rOpen.value, [targetId]: false };
}

const lightbox = ref(-1);
const closeEl = ref<HTMLButtonElement | null>(null);
let lastFocused: HTMLElement | null = null;
function openLightbox(index: number, event: MouseEvent) {
  lastFocused = event.currentTarget as HTMLElement | null;
  lightbox.value = index;
  nextTick(() => closeEl.value?.focus());
}
function closeLightbox() {
  lightbox.value = -1;
  lastFocused?.focus();
  lastFocused = null;
}
function onKey(e: KeyboardEvent) {
  if (e.key === 'Escape' && lightbox.value >= 0) closeLightbox();
}
onMounted(() => window.addEventListener('keydown', onKey));
onBeforeUnmount(() => window.removeEventListener('keydown', onKey));

function reset() {
  const base = post.value?.local ? [] : commentsFor(id.value);
  pool.value = base.map((c, i) =>
    i === 1 && post.value && !post.value.local
      ? {
          ...c,
          children: [
            { author: post.value.author.name, content: '谢谢提醒，这条我补进正文的条件清单里。' },
            { author: '社区管理员', content: '本帖已收录进话题精选，欢迎继续补充持续天数。' },
          ],
        }
      : c
  );
  mine.value = [];
  nested.value = {};
  rOpen.value = {};
  rText.value = {};
  cLiked.value = {};
  helped.value = {};
  draft.value = '';
  cErr.value = false;
  cOk.value = false;
  followed.value = false;
  liked.value = false;
  faved.value = false;
  lightbox.value = -1;
}
watch([id, post], reset, { immediate: true });

/* 同组件服务多个帖子：二次导航的新节点不再触发 observer，直接补可见态 */
watch(post, async () => {
  await nextTick();
  document.querySelectorAll('.post-page .reveal').forEach((el) => el.classList.add('is-in'));
});

function jumpComments() {
  document.getElementById('comments')?.scrollIntoView({ block: 'start' });
}
const isNum = (v: string) => /^[\d.,]+$/.test(v.trim());
</script>

<template>
  <div class="container post-page">
    <nav class="crumbs" aria-label="面包屑">
      <RouterLink to="/community">养生社区</RouterLink>
      <Icon name="caret-right" :size="12" />
      <RouterLink :to="`/community?topic=${post?.topic ?? ''}`">{{ post?.topic ?? '话题' }}</RouterLink>
      <Icon name="caret-right" :size="12" />
      <span>{{ crumbTitle || '帖子详情' }}</span>
    </nav>

    <div v-if="!post" class="card empty">
      <Icon name="chat-circle" :size="28" />
      <strong>帖子不存在或已删除</strong>
      <span>作者可能已撤回，或链接来自旧的分享记录。</span>
      <RouterLink class="btn ghost sm" to="/community">返回社区首页</RouterLink>
    </div>

    <div v-else class="pd-cols">
      <div class="pd-main">
        <article class="card article reveal">
          <header class="art-head">
            <span class="avatar">{{ post.author.initials }}</span>
            <div class="who">
              <p class="name">{{ post.author.name }}<span class="chip">{{ post.author.tag }}</span></p>
              <p class="when">{{ post.createdAt }} · 浏览 <b class="num">{{ compactCount(post.views) }}</b> · 收藏 <b class="num">{{ compactCount(favTotal) }}</b></p>
            </div>
            <button class="btn sm follow" :class="followed ? 'primary' : 'ghost'" type="button" :aria-pressed="followed" @click="followed = !followed">
              <Icon :name="followed ? 'check-circle' : 'plus'" :size="14" />{{ followed ? '已关注' : '关注' }}
            </button>
          </header>

          <p v-if="post.local" class="local-flag" role="status">
            <Icon name="check-circle" :size="14" />
            <span>发布成功。这条帖子只写入当前会话内存，刷新即清除，点赞与浏览从 0 开始。</span>
          </p>

          <p class="kind" :class="post.type">{{ post.type === 'qa' ? '问答' : '分享' }}</p>
          <h1 class="art-title">{{ post.title }}</h1>
          <ul class="pills">
            <li v-for="t in post.tags" :key="t">
              <RouterLink :to="`/community?q=${encodeURIComponent(t)}`"># {{ t }}</RouterLink>
            </li>
          </ul>

          <div class="art-body">
            <p v-for="(para, i) in post.paras" :key="i">{{ para }}</p>

            <figure v-if="post.table" class="tbl">
              <div class="tbl-wrap">
                <table>
                  <caption class="sr-only">作者自记数据</caption>
                  <thead>
                    <tr><th v-for="h in post.table.head" :key="h" scope="col">{{ h }}</th></tr>
                  </thead>
                  <tbody>
                    <tr v-for="(row, r) in post.table.rows" :key="r">
                      <td v-for="(cell, c) in row" :key="c" :class="{ num: isNum(cell) }">{{ cell }}</td>
                    </tr>
                  </tbody>
                </table>
              </div>
              <figcaption>作者自记数据，分值由本人评定，仅供同类场景参考。</figcaption>
            </figure>

            <div v-if="post.media.length" class="art-media">
              <button v-for="(m, i) in post.media" :key="m.src" class="thumb" type="button" :aria-label="`放大查看图片：${m.alt}`" @click="openLightbox(i, $event)">
                <img :src="m.src" :alt="m.alt" loading="lazy" />
              </button>
            </div>
          </div>

          <footer class="art-foot">
            <button type="button" :class="{ on: liked }" @click="liked = !liked">
              <Icon name="star" :size="15" :weight="liked ? 'fill' : 'regular'" /><span class="num">{{ likeTotal }}</span><em>点赞</em>
            </button>
            <button type="button" @click="jumpComments">
              <Icon name="chat-circle" :size="15" /><span class="num">{{ post.comments }}</span><em>评论</em>
            </button>
            <button type="button" :class="{ on: faved }" :aria-pressed="faved" @click="faved = !faved">
              <Icon :name="faved ? 'check-circle' : 'plus'" :size="15" /><span>{{ faved ? '已收藏' : '收藏' }}</span>
            </button>
          </footer>
        </article>

        <section v-if="relatedProducts.length" class="card block reveal">
          <header class="block-head"><h2>文中提到的商品</h2><RouterLink class="more" to="/shop/list">去商城</RouterLink></header>
          <div class="rel"><ProductCard v-for="p in relatedProducts" :key="p.id" :product="p" wide /></div>
          <p class="note">作者自述，不构成推荐依据。</p>
        </section>

        <section v-if="post.type === 'qa' && !post.local" class="card block reveal">
          <header class="block-head"><h2>专家回答</h2><p class="sub">共 {{ expertAnswers.length }} 条，采纳项优先显示</p></header>
          <ul class="answers">
            <li v-for="a in answers" :key="a.name" class="answer" :class="{ taken: a.accepted }">
              <div class="art-head">
                <span class="avatar sm">{{ a.initials }}</span>
                <div class="who">
                  <p class="name">{{ a.name }}<span v-if="a.accepted" class="taken-badge"><Icon name="seal-check" :size="12" />采纳</span></p>
                  <p class="when">{{ a.title }}</p>
                </div>
              </div>
              <p class="ans-body">{{ a.content }}</p>
              <button class="helpful" type="button" :class="{ on: helped[a.name] }" :aria-pressed="Boolean(helped[a.name])" @click="helped = { ...helped, [a.name]: !helped[a.name] }">
                <Icon name="check-circle" :size="14" />有用<em class="num">{{ a.likes + (helped[a.name] ? 1 : 0) }}</em>
              </button>
            </li>
          </ul>
          <p class="disclaim">平台不替代医生诊断，用药调整请遵医嘱。</p>
        </section>

        <section v-else-if="post.type === 'qa'" class="card block reveal">
          <header class="block-head"><h2>专家回答</h2><p class="sub">提问已提交</p></header>
          <div class="empty">
            <Icon name="clock" :size="26" />
            <strong>还没有专业回答</strong>
            <span>示例环境不会真的派单。补上设备型号与测量时间，回答会更有针对性。</span>
          </div>
        </section>

        <section id="comments" class="card block reveal">
          <header class="block-head"><h2>评论区</h2><p class="sub"><span class="num">{{ post.comments }}</span> 条讨论</p></header>

          <div class="composer">
            <textarea ref="taEl" v-model="draft" rows="3" maxlength="300" aria-label="写下你的评论" placeholder="补充你的条件：设备型号、测量时间、持续天数" @input="autosize(); cErr = false"></textarea>
            <div class="cbar">
              <p v-if="cErr" class="err" role="alert">说点什么再发布</p>
              <p v-else-if="cOk" class="ok">已发布，演示环境仅写入本地列表。</p>
              <p v-else class="note">请勿宣称根治或替代用药。</p>
              <button class="btn primary sm" :class="{ off: !draft.trim() }" type="button" :aria-disabled="!draft.trim()" @click="publish">
                <Icon name="arrow-right" :size="14" />发布
              </button>
            </div>
          </div>

          <ul v-if="comments.length" class="cmts">
            <li v-for="c in comments" :key="c.id" class="cmt">
              <span class="floor num">{{ c.floor ? `#${c.floor}` : '补' }}</span>
              <span class="avatar sm">{{ c.author.initials }}</span>
              <div class="cb">
                <p class="cwho">{{ c.author.name }}
                  <span v-if="roleOf(c) === 'author'" class="role">作者</span>
                  <span v-else-if="roleOf(c) === 'expert'" class="role">专业回答</span>
                  <em>{{ c.date }}</em>
                </p>
                <p class="ctext">{{ c.content }}</p>
                <div v-if="childrenOf(c).length" class="kid">
                  <p v-for="(k, ki) in childrenOf(c)" :key="ki"><strong>{{ k.author }}：</strong>{{ k.content }}</p>
                </div>
                <div class="cacts">
                  <button type="button" :class="{ on: cLiked[c.id] }" :aria-pressed="Boolean(cLiked[c.id])" @click="cLiked = { ...cLiked, [c.id]: !cLiked[c.id] }">
                    <Icon name="star" :size="13" :weight="cLiked[c.id] ? 'fill' : 'regular'" /><span class="num">{{ cCount(c) }}</span>
                  </button>
                  <button v-if="c.author.name === '我'" type="button" @click="rOpen[c.id] = !rOpen[c.id]">
                    <Icon name="chat-circle" :size="13" />回复
                  </button>
                </div>
                <div v-if="rOpen[c.id]" class="rbox">
                  <input v-model="rText[c.id]" type="text" aria-label="回复这条评论" placeholder="回复自己，会显示为楼中楼" @keyup.enter="publishReply(c.id)" />
                  <button class="btn ghost sm" type="button" @click="publishReply(c.id)">送出</button>
                </div>
              </div>
            </li>
          </ul>

          <div v-else class="empty">
            <Icon name="chats-circle" :size="26" />
            <strong>还没有评论</strong>
            <span>写下你遇到的同类情况，比一句「有用」更值得被回答。</span>
          </div>

          <button v-if="post.comments" class="btn ghost sm wide" type="button" disabled>查看全部 <span class="num">{{ post.comments }}</span> 条</button>
          <p v-if="post.comments" class="note">演示环境仅载入前 4 条。</p>
        </section>
      </div>

      <aside class="pd-side">
        <section class="card side reveal">
          <h2>发帖规范</h2>
          <ul class="guide">
            <li v-for="g in communityGuide" :key="g.title"><strong>{{ g.title }}</strong><p>{{ g.line }}</p></li>
          </ul>
        </section>
        <section class="card side reveal">
          <h2>热门话题</h2>
          <ul class="tps">
            <li v-for="t in hotTopics" :key="t.name"><RouterLink to="/community"><span>{{ t.name }}</span><em class="num">{{ compactCount(t.count) }}</em></RouterLink></li>
          </ul>
        </section>
        <section class="card side reveal">
          <h2>同主题帖子</h2>
          <ul class="same">
            <li v-for="p in sameTopic" :key="p.id">
              <RouterLink :to="`/community/post/${p.id}`">
                <p class="kind sm" :class="p.type">{{ p.type === 'qa' ? '问答' : '分享' }}</p>
                <p class="st">{{ p.title }}</p><em>{{ p.createdAt }}</em>
              </RouterLink>
            </li>
            <li v-if="!sameTopic.length" class="note">该主题下暂无其他帖子。</li>
          </ul>
        </section>
        <section class="card side ask reveal">
          <h2>提问提醒</h2>
          <p>血压、血糖类问题请附上测量时间与设备型号，回答更有针对性。</p>
          <RouterLink to="/ai/tongue"><Icon name="scan" :size="15" /><span>拍舌象，把体质写进提问</span></RouterLink>
        </section>
      </aside>
    </div>

    <div v-if="post" class="mobile-bar">
      <button type="button" :class="{ on: liked }" @click="liked = !liked">
        <Icon name="star" :size="16" :weight="liked ? 'fill' : 'regular'" /><span class="num">{{ likeTotal }}</span>
      </button>
      <button type="button" @click="jumpComments"><Icon name="chat-circle" :size="16" /><span>评论</span></button>
      <button type="button" :class="{ on: faved }" @click="faved = !faved">
        <Icon :name="faved ? 'check-circle' : 'plus'" :size="16" /><span>{{ faved ? '已收藏' : '收藏' }}</span>
      </button>
    </div>

    <Transition name="fade">
      <div v-if="post && lightbox >= 0" class="lightbox" role="dialog" aria-modal="true" aria-label="图片预览" @click.self="closeLightbox">
        <button ref="closeEl" class="icon-btn lb-close" type="button" aria-label="关闭" @click="closeLightbox"><Icon name="x" :size="18" /></button>
        <figure>
          <img :src="post.media[lightbox].src" :alt="post.media[lightbox].alt" />
          <figcaption>{{ post.media[lightbox].alt }}</figcaption>
        </figure>
      </div>
    </Transition>
  </div>
</template>

<style scoped lang="scss">
.post-page { display: grid; gap: 16px; }
.crumbs { display: flex; align-items: center; gap: 8px; color: var(--ink-3); font-size: 12.5px; }
.crumbs a:hover { color: var(--brand); }
.crumbs :deep(svg) { width: 10px; }

.pd-cols { display: grid; grid-template-columns: minmax(0, 1fr) 300px; gap: 18px; align-items: start; }
.pd-main, .pd-side { display: grid; gap: 16px; min-width: 0; }
.article { padding: 20px 22px; }
.block { padding: 18px 20px; }

.art-head { display: flex; align-items: center; gap: 10px; }
.avatar {
  display: grid; place-items: center; width: 36px; height: 36px; flex: none;
  border: 1px solid var(--brand-line); border-radius: var(--radius-pill);
  background: var(--brand-tint); color: var(--brand); font-weight: 700;
}
.avatar.sm { width: 30px; height: 30px; font-size: 13px; }
.who { min-width: 0; }
.who .name { display: flex; align-items: center; gap: 7px; font-size: 13.5px; font-weight: 600; }
.who .name .chip { height: 20px; font-size: 11px; }
.who .when { margin-top: 1px; color: var(--ink-3); font-size: 11.5px; font-weight: 400; }
.who .when b { font-weight: 600; color: var(--ink-2); }
.follow { margin-left: auto; }

.local-flag {
  display: flex; align-items: flex-start; gap: 7px; margin-top: 14px; padding: 9px 12px;
  border: 1px solid var(--brand-line); border-radius: var(--radius-md);
  background: var(--brand-tint); color: var(--brand); font-size: 12px; line-height: 1.6;
}
.local-flag :deep(svg) { flex: none; margin-top: 3px; }

.kind {
  display: inline-block; margin-top: 16px; padding: 2px 9px;
  border-radius: var(--radius-chip); background: var(--surface-3); color: var(--ink-2);
  font-size: 11.5px; font-weight: 600;
}
.kind.qa { background: var(--brand-tint); color: var(--brand); }
.kind.sm { margin: 0; padding: 1px 7px; font-size: 10.5px; }

.art-title { margin-top: 10px; max-width: 78ch; font-size: 25px; font-weight: 700; line-height: 1.35; letter-spacing: -0.02em; }
.pills { display: flex; flex-wrap: wrap; gap: 8px; margin-top: 12px; }
.pills a {
  display: inline-block; padding: 4px 12px; border: 1px solid var(--line); border-radius: var(--radius-pill);
  background: var(--surface-2); color: var(--ink-2); font-size: 12px;
}
.pills a:hover { border-color: var(--brand-line); background: var(--brand-tint); color: var(--brand); }

.art-body { display: grid; gap: 14px; margin-top: 18px; }
.art-body > * { min-width: 0; }
.art-body p { max-width: 78ch; color: var(--ink-2); font-size: 15px; line-height: 1.9; }
.sr-only { position: absolute; width: 1px; height: 1px; overflow: hidden; clip: rect(0 0 0 0); white-space: nowrap; }

.tbl-wrap { max-height: 320px; overflow: auto; border: 1px solid var(--line); border-radius: var(--radius-md); }
.tbl table { width: 100%; min-width: 420px; border-collapse: collapse; font-size: 13px; }
.tbl th, .tbl td { padding: 9px 12px; text-align: left; white-space: nowrap; border-bottom: 1px solid var(--line); border-right: 1px solid var(--line); }
.tbl th:last-child, .tbl td:last-child { border-right: 0; }
.tbl thead th { position: sticky; top: 0; z-index: 1; background: var(--surface-2); color: var(--ink-2); font-weight: 600; }
.tbl tbody tr:last-child td { border-bottom: 0; }
.tbl td.num { color: var(--ink); font-weight: 600; }
figcaption { margin-top: 8px; color: var(--ink-3); font-size: 11.5px; }

.art-media { display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); gap: 12px; }
.thumb { padding: 0; overflow: hidden; border: 1px solid var(--line); border-radius: var(--radius-md); background: var(--surface-3); cursor: zoom-in; }
.thumb:hover { border-color: var(--brand-line); }
.thumb img { width: 100%; aspect-ratio: 4 / 3; object-fit: cover; }

.art-foot { display: flex; gap: 8px; margin-top: 18px; padding-top: 14px; border-top: 1px solid var(--line); }
.art-foot button, .cacts button {
  display: inline-flex; align-items: center; gap: 6px; padding: 5px 12px; border: 0;
  border-radius: var(--radius-pill); background: none; color: var(--ink-3); font-size: 12.5px; cursor: pointer;
}
.art-foot em { font-style: normal; }
.art-foot button:hover, .cacts button:hover { color: var(--brand); background: var(--brand-tint); }
.art-foot button.on, .cacts button.on { color: var(--brand); font-weight: 600; }

.block-head { display: flex; align-items: baseline; justify-content: space-between; gap: 14px; flex-wrap: wrap; margin-bottom: 14px; }
.block-head h2 { font-size: 17px; font-weight: 700; }
.block-head .sub, .block-head .more { color: var(--ink-3); font-size: 12px; }
.block-head .more:hover { color: var(--brand); }
.note { color: var(--ink-3); font-size: 11.5px; line-height: 1.6; }
.rel { display: grid; gap: 12px; }

.answers { display: grid; gap: 12px; }
.answer { padding: 14px 16px; border: 1px solid var(--line); border-radius: var(--radius-md); background: var(--surface-2); }
.answer.taken { border-color: var(--brand-line); background: var(--brand-tint); }
.taken-badge { display: inline-flex; align-items: center; gap: 3px; padding: 1px 8px; border-radius: var(--radius-chip); background: var(--brand); color: var(--on-brand); font-size: 10.5px; font-weight: 700; }
.ans-body { margin-top: 10px; color: var(--ink-2); font-size: 13.5px; line-height: 1.75; }
.helpful {
  display: inline-flex; align-items: center; gap: 6px; margin-top: 12px; padding: 4px 12px;
  border: 1px solid var(--line-2); border-radius: var(--radius-pill); background: var(--surface);
  color: var(--ink-2); font-size: 12px; cursor: pointer;
}
.helpful em { font-style: normal; color: var(--ink-3); }
.helpful:hover, .helpful.on { border-color: var(--brand); color: var(--brand); }
.disclaim { margin-top: 12px; padding-top: 12px; border-top: 1px dashed var(--line-2); color: var(--ink-3); font-size: 11.5px; }

.composer { padding: 12px 14px; border: 1px solid var(--line); border-radius: var(--radius-md); background: var(--surface-2); }
.composer textarea {
  width: 100%; min-height: 74px; max-height: 126px; padding: 8px 10px; border: 1px solid var(--line);
  border-radius: var(--radius-sm); background: var(--surface); color: var(--ink); font-size: 13.5px;
  line-height: 1.6; resize: none; overflow-y: auto;
}
.composer textarea:focus { border-color: var(--brand); outline: none; }
.cbar { display: flex; align-items: center; justify-content: space-between; gap: 12px; margin-top: 10px; }
.cbar .err { color: var(--trade); font-size: 12px; font-weight: 600; }
.cbar .ok { color: var(--brand); font-size: 12px; }
.cbar .btn.off { opacity: 0.55; }

.cmts { display: grid; margin-top: 16px; }
.cmt { display: flex; align-items: flex-start; gap: 10px; padding: 12px 0; border-top: 1px solid var(--line); }
.floor { flex: none; width: 26px; padding-top: 5px; color: var(--ink-3); font-size: 11px; }
.cb { flex: 1; min-width: 0; }
.cwho { display: flex; align-items: center; gap: 7px; font-size: 13px; font-weight: 600; }
.cwho .role { padding: 1px 7px; border-radius: var(--radius-chip); background: var(--brand-tint); color: var(--brand); font-size: 10.5px; font-weight: 700; }
.cwho em { margin-left: auto; font-style: normal; color: var(--ink-3); font-size: 11px; font-weight: 400; }
.ctext { margin-top: 5px; color: var(--ink-2); font-size: 13.5px; line-height: 1.7; }
.kid { margin-top: 8px; padding: 8px 12px; border-left: 1px solid var(--line-2); border-radius: 0 var(--radius-sm) var(--radius-sm) 0; background: var(--surface-2); }
.kid p { color: var(--ink-2); font-size: 12.5px; line-height: 1.65; }
.kid strong { color: var(--brand); font-weight: 600; }
.cacts { display: flex; gap: 6px; margin-top: 8px; }
.rbox { display: flex; gap: 8px; margin-top: 8px; }
.rbox input { flex: 1; height: 34px; padding: 0 12px; border: 1px solid var(--line); border-radius: var(--radius-pill); background: var(--surface); }
.btn.wide { width: 100%; margin-top: 16px; }
.btn.wide[disabled] { opacity: 0.6; cursor: not-allowed; }

.side { padding: 16px 18px; }
.side h2 { margin-bottom: 12px; font-size: 15px; font-weight: 700; }
.guide { display: grid; gap: 10px; }
.guide strong { font-size: 12.5px; }
.guide p { margin-top: 2px; color: var(--ink-3); font-size: 11.5px; line-height: 1.6; }
.tps { display: grid; gap: 2px; }
.tps a { display: flex; align-items: center; justify-content: space-between; gap: 10px; padding: 7px 8px; border-radius: var(--radius-sm); color: var(--ink-2); font-size: 13px; }
.tps em { font-style: normal; color: var(--ink-3); font-size: 11.5px; }
.tps a:hover { background: var(--brand-tint); color: var(--brand); }
.same { display: grid; gap: 10px; }
.same a { display: grid; gap: 4px; padding: 10px 12px; border: 1px solid var(--line); border-radius: var(--radius-md); background: var(--surface-2); }
.same .st { font-size: 13px; line-height: 1.5; }
.same em { font-style: normal; color: var(--ink-3); font-size: 11px; }
.same a:hover { border-color: var(--brand-line); }
.same a:hover .st { color: var(--brand); }
.ask { border-color: var(--brand-line); background: var(--brand-tint); }
.ask p { color: var(--ink-2); font-size: 12.5px; line-height: 1.65; }
.ask a { display: flex; align-items: center; gap: 8px; margin-top: 12px; padding-top: 12px; border-top: 1px solid var(--brand-line); color: var(--brand); font-size: 13px; font-weight: 600; }

.lightbox { position: fixed; inset: 0; z-index: 95; display: grid; place-items: center; padding: 24px; background: var(--scrim); }
.lb-close { position: absolute; top: 20px; right: 20px; background: var(--surface); }
.lightbox figure { max-width: min(980px, 92vw); }
.lightbox figure img { width: 100%; border-radius: var(--radius-card); box-shadow: var(--shadow-md); }
.lightbox figcaption { margin-top: 12px; text-align: center; color: var(--surface); font-size: 12.5px; }
.fade-enter-active, .fade-leave-active { transition: opacity 0.2s var(--ease); }
.fade-enter-from, .fade-leave-to { opacity: 0; }

.mobile-bar { display: none; }

@media (max-width: 1080px) {
  .pd-cols { grid-template-columns: minmax(0, 1fr); }
}

@media (max-width: 640px) {
  .art-title { font-size: 21px; }
  .art-media { grid-template-columns: 1fr; }
  .mobile-bar {
    position: sticky; bottom: 0; display: flex; gap: 8px; padding: 8px 12px;
    border: 1px solid var(--line); border-radius: var(--radius-card); background: var(--surface); box-shadow: var(--shadow-md);
  }
  .mobile-bar button {
    flex: 1; display: inline-flex; align-items: center; justify-content: center; gap: 6px; height: 38px;
    border: 1px solid var(--line); border-radius: var(--radius-pill); background: var(--surface-2);
    color: var(--ink-2); font-size: 13px; cursor: pointer;
  }
  .mobile-bar button.on { border-color: var(--brand); background: var(--brand-tint); color: var(--brand); font-weight: 600; }
}
</style>
