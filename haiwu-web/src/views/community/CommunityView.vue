<script setup lang="ts">
import { computed } from 'vue'
import { useCommunityStore } from '@/stores/community'
import { relativeTime } from '@/utils/format'

const community = useCommunityStore()

const topics = computed(() => community.topics)

function like(p: { likes: number }) {
  p.likes += 1
}
</script>

<template>
  <div class="community">
    <aside class="panel topics">
      <div class="panel-title"><h3>话题</h3></div>
      <ul class="t-list">
        <li>
          <button :class="{ on: community.activeTopic === '全部' }" @click="community.activeTopic = '全部'">
            <span>全部</span><span class="t-num num-data">{{ community.posts.length }}</span>
          </button>
        </li>
        <li v-for="t in topics" :key="t.name">
          <button :class="{ on: community.activeTopic === t.name }" @click="community.activeTopic = t.name">
            <span>{{ t.name }}</span><span class="t-num num-data">{{ t.count }}</span>
          </button>
        </li>
      </ul>
      <div class="compose-cta">
        <el-button type="primary" plain>分享我的调养记录</el-button>
      </div>
    </aside>

    <section class="feed">
      <article v-for="p in community.filtered" :key="p.id" class="post panel">
        <div class="p-head">
          <h4 class="p-title">{{ p.title }}</h4>
          <span v-if="p.expertAnswered" class="badge-expert">有药师解答</span>
        </div>
        <p class="p-excerpt">{{ p.excerpt }}</p>
        <div class="p-meta">
          <span class="author">{{ p.author }}</span>
          <span class="tag cst">{{ p.constitutionTag }}</span>
          <span class="tag topic">{{ p.topic }}</span>
          <span class="time num-data">{{ relativeTime(p.createdAt) }}</span>
          <span class="acts">
            <button class="act" @click="like(p)">赞 {{ p.likes }}</button>
            <button class="act">收藏 {{ p.favorites }}</button>
          </span>
        </div>
      </article>
    </section>
  </div>
</template>

<style scoped lang="scss">
.community {
  display: grid;
  grid-template-columns: 280px minmax(0, 1fr);
  gap: 20px;
  align-items: start;
}

.topics {
  position: sticky;
  top: 96px;

  .panel-title {
    margin-bottom: 8px;
  }
}

.t-list {
  margin: 0;
  padding: 0;
  list-style: none;

  li + li {
    border-top: 1px solid $line;
  }

  button {
    width: 100%;
    display: flex;
    justify-content: space-between;
    align-items: baseline;
    gap: 10px;
    background: none;
    border: none;
    padding: 10px 4px;
    font-size: 14px;
    font-family: $sans;
    color: $text-2;
    cursor: pointer;
    text-align: left;

    &:hover {
      color: $ink;
    }

    &.on {
      color: $ink;
      font-weight: 600;
      position: relative;

      &::before {
        content: '';
        position: absolute;
        left: -24px;
        top: 14px;
        bottom: 14px;
        width: 3px;
        border-radius: 2px;
        background: $cinnabar;
      }
    }
  }

  .t-num {
    font-size: 12px;
    color: $text-3;
  }
}

.compose-cta {
  margin-top: 16px;
}

.feed {
  display: flex;
  flex-direction: column;
  gap: 16px;
}

.post {
  padding: 20px 24px;
}

.p-head {
  display: flex;
  align-items: center;
  gap: 12px;
}

.p-title {
  font-size: 17px;
}

.badge-expert {
  font-size: 12px;
  color: $jade;
  border: 1px solid rgba(106, 156, 127, 0.5);
  border-radius: $radius-chip;
  padding: 0 8px;
  line-height: 20px;
  white-space: nowrap;
}

.p-excerpt {
  margin: 8px 0 12px;
  color: $text-2;
  font-size: 14px;
  line-height: 1.8;
  max-width: 68ch;
}

.p-meta {
  display: flex;
  align-items: center;
  gap: 10px;
  font-size: 12px;
  color: $text-3;

  .author {
    color: $text-1;
    font-weight: 600;
  }

  .time {
    margin-left: 4px;
  }

  .acts {
    margin-left: auto;
    display: flex;
    gap: 8px;
  }

  .act {
    background: none;
    border: 1px solid $line-strong;
    border-radius: $radius-chip;
    padding: 2px 10px;
    font-size: 12px;
    font-family: $sans;
    color: $text-2;
    cursor: pointer;

    &:hover {
      border-color: $cinnabar;
      color: $cinnabar;
    }
  }
}
</style>
