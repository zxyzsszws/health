<script setup lang="ts">
import { computed, ref } from 'vue';
import Icon from '@/components/Icon.vue';
import { topics } from '@/api/community';
import { useCommunityStore } from '@/stores/community';
import { useReveal } from '@/composables/useReveal';
import { compactCount } from '@/utils/format';

useReveal();

const store = useCommunityStore();

const filter = ref<'all' | 'share' | 'qa'>('all');
const activeTopic = ref('全部');
const liked = ref<Record<string, boolean>>({});
const likedExtra = ref<Record<string, number>>({});

const visible = computed(() =>
  store.allPosts.filter((p) => {
    if (filter.value !== 'all' && p.type !== filter.value) return false;
    if (activeTopic.value !== '全部' && p.topic !== activeTopic.value) return false;
    return true;
  })
);

const counts = computed(() => ({
  all: store.allPosts.length,
  share: store.allPosts.filter((p) => p.type === 'share').length,
  qa: store.allPosts.filter((p) => p.type === 'qa').length,
}));

function toggleLike(id: string) {
  const on = !liked.value[id];
  liked.value = { ...liked.value, [id]: on };
  likedExtra.value = { ...likedExtra.value, [id]: on ? 1 : 0 };
}

function likeCount(id: string, base: number) {
  return base + (likedExtra.value[id] ?? 0);
}
</script>

<template>
  <div class="container community">
    <header class="comm-head">
      <div>
        <h1>养生社区</h1>
        <p>经验分享与真实提问，帖子由作者自述，不构成医疗建议。</p>
      </div>
      <RouterLink class="btn primary" to="/community/compose">
        <Icon name="plus" :size="15" />发帖
      </RouterLink>
    </header>

    <div class="comm-cols">
      <div class="stream">
        <div class="filters">
          <button
            v-for="f in (['all', 'share', 'qa'] as const)"
            :key="f"
            type="button"
            :class="{ on: filter === f }"
            @click="filter = f"
          >
            {{ { all: '全部', share: '经验分享', qa: '问答' }[f] }}
            <em class="num">{{ counts[f] }}</em>
          </button>
        </div>

        <p v-if="activeTopic !== '全部'" class="topic-on">
          <Icon name="chat-circle" :size="13" />
          <span>话题：{{ activeTopic }}</span>
          <button type="button" @click="activeTopic = '全部'">取消筛选</button>
        </p>

        <TransitionGroup name="list" tag="div" class="posts">
          <article v-for="p in visible" :key="p.id" class="post card reveal">
            <header class="post-head">
              <span class="avatar">{{ p.author.initials }}</span>
              <div class="who">
                <p class="name">
                  {{ p.author.name }}
                  <span class="chip">{{ p.author.tag }}</span>
                </p>
                <p class="when">
                  {{ p.createdAt }} · {{ p.topic }}
                  <em v-if="p.local" class="local">本机发布，未落库</em>
                </p>
              </div>
              <span class="kind" :class="p.type">{{ p.type === 'qa' ? '问答' : '分享' }}</span>
            </header>

            <h2 class="post-title">
              <RouterLink :to="`/community/post/${p.id}`">{{ p.title }}</RouterLink>
            </h2>
            <p class="post-body">{{ p.content }}</p>

            <div v-if="p.media.length" class="post-media" :class="{ solo: p.media.length === 1 }">
              <img v-for="m in p.media" :key="m.src" :src="m.src" :alt="m.alt" loading="lazy" />
            </div>

            <footer class="post-foot">
              <button type="button" :class="{ on: liked[p.id] }" @click="toggleLike(p.id)">
                <Icon name="star" :size="15" :weight="liked[p.id] ? 'fill' : 'regular'" />
                <span class="num">{{ likeCount(p.id, p.likes) }}</span>
              </button>
              <RouterLink :to="`/community/post/${p.id}`" class="act">
                <Icon name="chat-circle" :size="15" />
                <span class="num">{{ p.comments }}</span>
                <em v-if="p.answered">已有 {{ p.answered }} 答</em>
              </RouterLink>
              <RouterLink :to="`/community/post/${p.id}`" class="act">
                <Icon name="arrow-right" :size="15" />
                <span>查看详情</span>
              </RouterLink>
            </footer>
          </article>
        </TransitionGroup>

        <div v-if="!visible.length" class="empty">
          <Icon name="chat-circle" :size="28" />
          <strong>{{ activeTopic === '全部' ? '该分类暂无帖子' : `${activeTopic} 下还没有帖子` }}</strong>
          <span>示例数据只有 {{ store.allPosts.length }} 篇，换一个话题，或先写下你的问题。</span>
          <div class="empty-acts">
            <button class="btn ghost sm" type="button" @click="filter = 'all'; activeTopic = '全部'">
              看全部帖子
            </button>
            <RouterLink class="btn primary sm" to="/community/compose">
              <Icon name="plus" :size="14" />
              发帖
            </RouterLink>
          </div>
        </div>
      </div>

      <aside class="comm-side">
        <section class="card side-block">
          <h2>热门话题</h2>
          <ul class="topic-list">
            <li v-for="t in topics" :key="t.name">
              <button type="button" :class="{ on: activeTopic === t.name }" @click="activeTopic = t.name">
                <span>{{ t.name }}</span>
                <em class="num">{{ compactCount(t.count) }}</em>
              </button>
            </li>
          </ul>
        </section>

        <section class="card side-block ask">
          <h2>提问前先看</h2>
          <p>血压、血糖类问题请附上测量时间与设备型号，回答更有针对性。</p>
          <RouterLink to="/ai/tongue">
            <Icon name="scan" :size="15" />
            <span>拍舌象，把体质写进提问</span>
          </RouterLink>
        </section>

        <section class="card side-block">
          <h2>本周作者榜</h2>
          <ol class="rank">
            <li v-for="(name, i) in ['苏明澈', '郑立言', '沈茉']" :key="name">
              <span class="rank-i num">{{ i + 1 }}</span>
              <span class="rank-name">{{ name }}</span>
              <em>{{ [412, 341, 213][i] }} 赞</em>
            </li>
          </ol>
        </section>
      </aside>
    </div>
  </div>
</template>

<style scoped lang="scss">
.community {
  display: grid;
  gap: 18px;
}

.comm-head {
  display: flex;
  align-items: flex-end;
  justify-content: space-between;
  gap: 16px;
  flex-wrap: wrap;

  h1 {
    font-size: 26px;
    font-weight: 700;
    letter-spacing: -0.02em;
  }

  p {
    margin-top: 4px;
    color: var(--ink-3);
    font-size: 13px;
    max-width: 58ch;
  }
}

.comm-cols {
  display: grid;
  grid-template-columns: minmax(0, 1fr) 300px;
  gap: 18px;
  align-items: start;
}

.stream {
  display: grid;
  gap: 14px;
  min-width: 0;
}

.filters {
  display: flex;
  gap: 6px;

  button {
    display: inline-flex;
    align-items: center;
    gap: 6px;
    padding: 6px 14px;
    border: 1px solid var(--line);
    border-radius: var(--radius-pill);
    background: var(--surface);
    color: var(--ink-2);
    font-size: 13px;
    cursor: pointer;

    em {
      font-style: normal;
      color: var(--ink-3);
      font-size: 11.5px;
    }

    &:hover {
      border-color: var(--brand-line);
      color: var(--brand);
    }

    &.on {
      background: var(--brand);
      border-color: var(--brand);
      color: var(--on-brand);
      font-weight: 600;

      em {
        color: var(--on-brand);
        opacity: 0.8;
      }
    }
  }
}

.topic-on {
  display: flex;
  align-items: center;
  gap: 8px;
  padding: 7px 12px;
  border: 1px dashed var(--brand-line);
  border-radius: var(--radius-md);
  background: var(--brand-tint);
  color: var(--brand);
  font-size: 12.5px;

  :deep(svg) {
    flex: none;
  }

  button {
    margin-left: auto;
    border: 0;
    background: none;
    color: var(--brand);
    font-size: 12px;
    font-weight: 600;
    cursor: pointer;
    text-decoration: underline;
  }
}

.posts {
  display: grid;
  gap: 14px;
}

.post {
  padding: 18px 20px;
}

.post-head {
  display: flex;
  align-items: center;
  gap: 10px;

  .avatar {
    display: grid;
    place-items: center;
    width: 34px;
    height: 34px;
    border-radius: var(--radius-pill);
    background: var(--brand-tint);
    border: 1px solid var(--brand-line);
    color: var(--brand);
    font-weight: 700;
    flex: none;
  }
}

.who {
  min-width: 0;

  .name {
    display: flex;
    align-items: center;
    gap: 7px;
    font-size: 13.5px;
    font-weight: 600;

    .chip {
      height: 20px;
      font-size: 11px;
    }
  }

  .when {
    color: var(--ink-3);
    font-size: 11.5px;

    .local {
      font-style: normal;
      color: var(--brand);
    }
  }
}

.kind {
  margin-left: auto;
  padding: 2px 9px;
  border-radius: var(--radius-chip);
  background: var(--surface-3);
  color: var(--ink-2);
  font-size: 11.5px;
  font-weight: 600;
  flex: none;

  &.qa {
    background: var(--brand-tint);
    color: var(--brand);
  }
}

.post-title {
  margin-top: 12px;
  font-size: 17px;
  font-weight: 700;
  line-height: 1.45;

  a:hover {
    color: var(--brand);
  }
}

.post-body {
  margin-top: 6px;
  color: var(--ink-2);
  font-size: 13.5px;
  line-height: 1.75;
  max-width: 78ch;
  /* 自建帖子可能很长，信息流里固定截到 4 行 */
  display: -webkit-box;
  -webkit-box-orient: vertical;
  -webkit-line-clamp: 4;
  overflow: hidden;
}

.post-media {
  display: grid;
  grid-template-columns: repeat(3, 1fr);
  gap: 10px;
  margin-top: 12px;

  &.solo {
    grid-template-columns: minmax(0, 460px);
  }

  img {
    width: 100%;
    aspect-ratio: 4 / 3;
    object-fit: cover;
    border-radius: var(--radius-md);
  }
}

.post-foot {
  display: flex;
  align-items: center;
  gap: 8px;
  margin-top: 14px;
  padding-top: 12px;
  border-top: 1px solid var(--line);

  button,
  .act {
    display: inline-flex;
    align-items: center;
    gap: 6px;
    padding: 5px 12px;
    border: 1px solid transparent;
    border-radius: var(--radius-pill);
    background: none;
    color: var(--ink-3);
    font-size: 12.5px;
    cursor: pointer;

    em {
      font-style: normal;
      color: var(--brand);
    }

    &:hover {
      color: var(--brand);
      background: var(--brand-tint);
    }

    &.on {
      color: var(--brand);
      font-weight: 600;
    }
  }
}

.comm-side {
  display: grid;
  gap: 16px;
}

.side-block {
  padding: 16px 18px;

  h2 {
    font-size: 15px;
    font-weight: 700;
    margin-bottom: 12px;
  }
}

.topic-list {
  display: grid;
  gap: 2px;

  button {
    display: flex;
    align-items: center;
    justify-content: space-between;
    gap: 10px;
    width: 100%;
    padding: 7px 8px;
    border: 0;
    border-radius: var(--radius-sm);
    background: none;
    color: var(--ink-2);
    font-size: 13px;
    text-align: left;
    cursor: pointer;

    em {
      font-style: normal;
      color: var(--ink-3);
      font-size: 11.5px;
    }

    &:hover {
      background: var(--brand-tint);
      color: var(--brand);
    }

    &.on {
      background: var(--brand-tint);
      color: var(--brand);
      font-weight: 600;
    }
  }
}

.ask {
  background: var(--brand-tint);
  border-color: var(--brand-line);

  p {
    color: var(--ink-2);
    font-size: 12.5px;
    line-height: 1.65;
  }

  a {
    display: flex;
    align-items: center;
    gap: 8px;
    margin-top: 12px;
    padding-top: 12px;
    border-top: 1px solid var(--brand-line);
    color: var(--brand);
    font-size: 13px;
    font-weight: 600;
  }
}

.rank {
  display: grid;
  gap: 8px;
  counter-reset: rank;

  li {
    display: flex;
    align-items: center;
    gap: 10px;
    font-size: 13px;
  }

  .rank-i {
    display: grid;
    place-items: center;
    width: 20px;
    height: 20px;
    border-radius: var(--radius-pill);
    background: var(--surface-3);
    color: var(--ink-2);
    font-size: 11px;
    font-weight: 700;
  }

  li:first-child .rank-i {
    background: var(--brand);
    color: var(--on-brand);
  }

  .rank-name {
    color: var(--ink);
  }

  em {
    margin-left: auto;
    font-style: normal;
    color: var(--ink-3);
    font-size: 11.5px;
  }
}

.empty-acts {
  display: flex;
  gap: 8px;
}

.list-enter-active,
.list-leave-active {
  transition: opacity 0.25s var(--ease), transform 0.25s var(--ease);
}

.list-enter-from,
.list-leave-to {
  opacity: 0;
  transform: translateY(10px);
}

.list-leave-active {
  position: absolute;
}

@media (max-width: 1080px) {
  .comm-cols {
    grid-template-columns: 1fr;
  }
}

@media (max-width: 640px) {
  .post-media {
    grid-template-columns: 1fr;
  }

  .post-foot .act:last-child {
    display: none;
  }
}
</style>
