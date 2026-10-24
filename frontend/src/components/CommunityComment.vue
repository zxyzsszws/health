<script setup lang="ts">
import type { Comment } from '@/api/community';
defineProps<{ comment: Comment; canDelete: boolean; canAccept: boolean; loggedIn: boolean; busy: boolean }>();
defineEmits<{ like: []; remove: []; accept: []; reply: [] }>();
</script>
<template>
  <article class="comment">
    <header><span><b>{{ comment.author.name }}</b> <small>{{ comment.role === 'expert' ? '专家回答' : comment.role === 'author' ? '作者' : '' }}</small><em v-if="comment.accepted">已采纳</em></span><small>{{ comment.createdAt }} · {{ comment.floorNo ? `${comment.floorNo} 楼` : '回复' }}</small></header>
    <small v-if="comment.role === 'expert'">{{ comment.expertTitle }} {{ comment.organization }}</small><p>{{ comment.content }}</p>
    <footer><button class="btn ghost sm" :disabled="busy" :aria-pressed="comment.liked" @click="$emit('like')">{{ comment.liked ? '取消有用' : '有用' }} {{ comment.likeCount }}</button><button v-if="loggedIn && !comment.parentId" class="btn ghost sm" :disabled="busy" @click="$emit('reply')">回复</button><button v-if="canDelete" class="btn ghost sm" :disabled="busy" @click="$emit('remove')">删除</button><button v-if="canAccept && comment.role === 'expert' && !comment.parentId" class="btn ghost sm" :disabled="busy" @click="$emit('accept')">{{ comment.accepted ? '取消采纳' : '采纳' }}</button></footer>
    <slot />
  </article>
</template>
<style scoped lang="scss">.comment{border-top:1px solid var(--line);padding:16px 0;display:grid;gap:10px}header,footer{display:flex;align-items:center;gap:12px;flex-wrap:wrap}header{justify-content:space-between}small{color:var(--ink-3)}em{margin-left:12px;color:var(--brand);font-style:normal}p{white-space:pre-wrap;overflow-wrap:anywhere;line-height:1.8}</style>
