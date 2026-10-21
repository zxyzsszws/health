<script setup lang="ts">
import { computed, onMounted, ref } from 'vue';
import { useRoute, useRouter } from 'vue-router';
import Icon from '@/components/Icon.vue';
import {
  attachableMedia,
  communityGuide,
  constitutionTags,
  postLimits,
  topicNames,
  topics,
  type Post,
} from '@/api/community';
import { useCommunityStore, type FormField } from '@/stores/community';
import { useUserStore } from '@/stores/user';
import { useReveal } from '@/composables/useReveal';

useReveal();

const store = useCommunityStore();
const user = useUserStore();
const route = useRoute();
const router = useRouter();

const form = computed(() => store.form);
const blurred = ref<Partial<Record<FormField, boolean>>>({});
const submitted = ref(false);
const tagInput = ref('');
const tagTip = ref('');
const mediaTip = ref('');

const topicCounts = computed(() =>
  topicNames.map((name) => ({ name, count: topics.find((t) => t.name === name)?.count ?? 0 }))
);

onMounted(() => {
  const preset = String(route.query.topic ?? '');
  if (topicNames.includes(preset)) form.value.topic = preset;
});

function errOf(field: FormField) {
  if (!(submitted.value || blurred.value[field])) return '';
  return store.errors[field] ?? '';
}

function switchType(next: Post['type']) {
  form.value.type = next;
}

function addTag() {
  const raw = tagInput.value.trim();
  if (!raw) return;
  if (raw.length > postLimits.tagLen) {
    tagTip.value = `单个标签不超过 ${postLimits.tagLen} 字`;
    return;
  }
  if (form.value.tags.includes(raw)) {
    tagTip.value = '该标签已添加';
    return;
  }
  if (form.value.tags.length >= postLimits.tagMax) {
    tagTip.value = `最多 ${postLimits.tagMax} 个标签`;
    return;
  }
  form.value.tags = [...form.value.tags, raw];
  tagInput.value = '';
  tagTip.value = '';
}

function removeTag(tag: string) {
  form.value.tags = form.value.tags.filter((t) => t !== tag);
  tagTip.value = '';
}

const pickedSrc = computed(() => new Set(form.value.media.map((m) => m.src)));

function toggleMedia(item: { src: string; alt: string }) {
  if (pickedSrc.value.has(item.src)) {
    form.value.media = form.value.media.filter((m) => m.src !== item.src);
    mediaTip.value = '';
    return;
  }
  if (form.value.media.length >= postLimits.mediaMax) {
    mediaTip.value = `最多 ${postLimits.mediaMax} 张配图`;
    return;
  }
  form.value.media = [...form.value.media, item];
  mediaTip.value = '';
}

async function submit() {
  submitted.value = true;
  if (store.invalid) return;
  const id = await store.publish();
  if (id) await router.push(`/community/post/${id}`);
}

function clearAll() {
  store.resetForm();
  submitted.value = false;
  blurred.value = {};
  tagInput.value = '';
  tagTip.value = '';
  mediaTip.value = '';
}
</script>

<template>
  <div class="container compose">
    <nav class="crumbs" aria-label="面包屑">
      <RouterLink to="/community">养生社区</RouterLink>
      <Icon name="caret-right" :size="12" />
      <span>发布帖子</span>
    </nav>

    <header class="cp-head">
      <div>
        <h1>发布帖子</h1>
        <p>写下条件与观察：设备型号、测量时间、持续天数。缺一项，回答质量就会下降。</p>
      </div>
      <RouterLink class="btn ghost" to="/community">
        <Icon name="chat-circle" :size="15" />
        返回列表
      </RouterLink>
    </header>

    <div class="cp-cols">
      <form class="card cp-form reveal" novalidate @submit.prevent="submit">
        <section class="grp">
          <div class="grp-head">
            <h2>帖子类型</h2>
            <span class="req">必填</span>
          </div>
          <div class="types">
            <button
              type="button"
              class="type"
              :class="{ on: form.type === 'share' }"
              :aria-pressed="form.type === 'share'"
              @click="switchType('share')"
            >
              <span class="type-ico"><Icon name="leaf" :size="17" /></span>
              <span class="type-txt">
                <strong>经验分享</strong>
                <em>记录自己做过的事与看到的变化</em>
              </span>
            </button>
            <button
              type="button"
              class="type"
              :class="{ on: form.type === 'qa' }"
              :aria-pressed="form.type === 'qa'"
              @click="switchType('qa')"
            >
              <span class="type-ico"><Icon name="chat-circle" :size="17" /></span>
              <span class="type-txt">
                <strong>真实提问</strong>
                <em>把困惑说清楚，等专业的人补充</em>
              </span>
            </button>
          </div>
        </section>

        <section class="grp">
          <div class="grp-head">
            <label for="cp-title">标题</label>
            <span class="req">必填</span>
            <span class="count num">{{ store.titleLen }} / {{ postLimits.titleMax }}</span>
          </div>
          <input
            id="cp-title"
            v-model="form.title"
            type="text"
            maxlength="40"
            placeholder="例：足浴包用了 30 袋，我把水温计放进了购物车"
            autocomplete="off"
            aria-describedby="cp-title-msg"
            @blur="blurred.title = true"
          />
          <p id="cp-title-msg" class="field-msg" :class="{ err: !!errOf('title') }">
            <template v-if="errOf('title')">{{ errOf('title') }}</template>
            <template v-else>写清场景与时间跨度，比写结论更有用。</template>
          </p>
        </section>

        <section class="grp">
          <div class="grp-head">
            <label for="cp-body">正文</label>
            <span class="req">必填</span>
            <span class="count num">{{ store.bodyLen }} / {{ postLimits.bodyMax }}</span>
          </div>
          <textarea
            id="cp-body"
            v-model="form.content"
            rows="9"
            maxlength="1000"
            placeholder="按时间顺序写：起始情况、做了什么、第几天出现变化、哪些没有变。空行会分成段落。"
            aria-describedby="cp-body-msg"
            @blur="blurred.content = true"
          ></textarea>
          <p id="cp-body-msg" class="field-msg" :class="{ err: !!errOf('content') }">
            <template v-if="errOf('content')">{{ errOf('content') }}</template>
            <template v-else>涉及加减药的问题请留给医生，平台不做判断。</template>
          </p>
        </section>

        <section class="grp">
          <div class="grp-head">
            <h2 id="cp-topic-label">话题</h2>
            <span class="req">必填</span>
          </div>
          <div class="chips" role="group" aria-labelledby="cp-topic-label">
            <button
              v-for="t in topicCounts"
              :key="t.name"
              type="button"
              class="pick"
              :class="{ on: form.topic === t.name }"
              :aria-pressed="form.topic === t.name"
              @click="form.topic = t.name; blurred.topic = true"
            >
              {{ t.name }}
              <em class="num">{{ t.count.toLocaleString('zh-CN') }}</em>
            </button>
          </div>
          <p class="field-msg" :class="{ err: !!errOf('topic') }">
            <template v-if="errOf('topic')">{{ errOf('topic') }}</template>
            <template v-else>话题决定帖子出现在哪个筛选下，只能选一个。</template>
          </p>
        </section>

        <section class="grp">
          <div class="grp-head">
            <label for="cp-tag">补充标签</label>
            <span class="opt">选填，最多 {{ postLimits.tagMax }} 个</span>
          </div>
          <div class="tag-row">
            <input
              id="cp-tag"
              v-model="tagInput"
              type="text"
              :maxlength="postLimits.tagLen"
              placeholder="例：办公室场景"
              autocomplete="off"
              @keyup.enter.prevent="addTag"
            />
            <button class="btn ghost sm" type="button" @click="addTag">
              <Icon name="plus" :size="14" />
              添加
            </button>
          </div>
          <div v-if="form.tags.length || tagTip" class="chips">
            <span v-for="t in form.tags" :key="t" class="tag-chip">
              {{ t }}
              <button type="button" :aria-label="`删除标签 ${t}`" @click="removeTag(t)">
                <Icon name="x" :size="12" />
              </button>
            </span>
            <p v-if="tagTip" class="field-msg err inline">{{ tagTip }}</p>
          </div>
        </section>

        <section class="grp">
          <div class="grp-head">
            <h2 id="cp-media-label">配图</h2>
            <span class="opt">选填，最多 {{ postLimits.mediaMax }} 张</span>
          </div>
          <div class="media-grid" role="group" aria-labelledby="cp-media-label">
            <button
              v-for="m in attachableMedia"
              :key="m.src"
              type="button"
              class="media"
              :class="{ on: pickedSrc.has(m.src) }"
              :aria-pressed="pickedSrc.has(m.src)"
              :aria-label="`${pickedSrc.has(m.src) ? '取消选择' : '选择'}配图：${m.alt}`"
              @click="toggleMedia(m)"
            >
              <img :src="m.src" :alt="m.alt" loading="lazy" />
              <span v-if="pickedSrc.has(m.src)" class="media-mark"><Icon name="check-circle" :size="15" weight="fill" /></span>
            </button>
          </div>
          <p v-if="mediaTip" class="field-msg err">{{ mediaTip }}</p>
          <p v-else-if="form.media.length" class="field-msg">已选 {{ form.media.length }} 张，会显示在帖子正文下方。</p>
          <p v-else class="field-msg">演示环境不接文件上传，可从站内实拍素材中选取。</p>
          <button class="btn ghost sm" type="button" disabled>
            <Icon name="upload-simple" :size="14" />
            上传本机照片
            <span class="unavailable">演示未开通</span>
          </button>
        </section>

        <section class="grp">
          <div class="grp-head">
            <h2 id="cp-cons-label">署名体质</h2>
            <span class="opt">显示在头像旁</span>
          </div>
          <div class="chips" role="group" aria-labelledby="cp-cons-label">
            <button
              v-for="c in constitutionTags"
              :key="c"
              type="button"
              class="pick slim"
              :class="{ on: form.constitution === c }"
              :aria-pressed="form.constitution === c"
              @click="form.constitution = c"
            >
              {{ c }}
            </button>
          </div>
        </section>

        <section class="grp">
          <label class="agree" :class="{ bad: !!errOf('disclosed') }">
            <input v-model="form.disclosed" type="checkbox" class="sr" @blur="blurred.disclosed = true" />
            <span class="box" :class="{ on: form.disclosed }" aria-hidden="true">
              <Icon v-if="form.disclosed" name="check-circle" :size="15" weight="fill" />
            </span>
            <span class="agree-text">
              我确认内容为个人体验记录，不构成诊断、疗效结论或用药建议；加减药以医生意见为准。
            </span>
          </label>
          <p v-if="errOf('disclosed')" class="field-msg err" role="alert">{{ errOf('disclosed') }}</p>
        </section>

        <Transition name="sheet">
          <p v-if="store.auditError" class="audit" role="alert">
            <Icon name="warning-circle" :size="16" />
            <span>{{ store.auditError }}</span>
          </p>
        </Transition>

        <footer class="cp-foot">
          <button class="btn primary lg" type="submit" :disabled="store.publishing">
            <Icon :name="store.publishing ? 'arrows-clockwise' : 'arrow-right'" :size="16" :class="{ spin: store.publishing }" />
            {{ store.publishing ? '发布中' : '发布帖子' }}
          </button>
          <button class="btn ghost lg" type="button" :disabled="store.publishing" @click="clearAll">清空重填</button>
          <p class="foot-note">
            演示环境不落库：帖子只写入当前会话内存，刷新即清除；点赞与浏览量从 0 开始。
          </p>
        </footer>
      </form>

      <aside class="cp-side">
        <section class="card side reveal">
          <h2>发帖规范</h2>
          <ul class="guide">
            <li v-for="g in communityGuide" :key="g.title">
              <strong>{{ g.title }}</strong>
              <p>{{ g.line }}</p>
            </li>
          </ul>
        </section>

        <section class="card side reveal">
          <h2>发布去向</h2>
          <ul class="meta-list">
            <li>
              <span>作者</span>
              <em>{{ user.nickname }} · {{ form.constitution }}</em>
            </li>
            <li>
              <span>话题</span>
              <em>{{ form.topic || '未选择' }}</em>
            </li>
            <li>
              <span>类型</span>
              <em>{{ form.type === 'qa' ? '问答' : '经验分享' }}</em>
            </li>
            <li>
              <span>配图</span>
              <em>{{ form.media.length ? `${form.media.length} 张` : '无' }}</em>
            </li>
          </ul>
        </section>

        <section class="card side ask reveal">
          <h2>想先看看别人怎么写</h2>
          <p>示例帖子保留了作者的自记表格与条件清单，照着结构填空最快。</p>
          <RouterLink to="/community">
            <Icon name="list-checks" :size="15" />
            <span>浏览社区首页</span>
          </RouterLink>
        </section>
      </aside>
    </div>
  </div>
</template>

<style scoped lang="scss">
.compose {
  display: grid;
  gap: 16px;
}

.crumbs {
  display: flex;
  align-items: center;
  gap: 8px;
  color: var(--ink-3);
  font-size: 12.5px;

  a:hover {
    color: var(--brand);
  }

  :deep(svg) {
    width: 10px;
  }
}

.cp-head {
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
    max-width: 62ch;
    color: var(--ink-3);
    font-size: 13px;
  }
}

.cp-cols {
  display: grid;
  grid-template-columns: minmax(0, 1fr) 300px;
  gap: 18px;
  align-items: start;
}

.cp-form {
  display: grid;
  gap: 22px;
  min-width: 0;
  padding: 22px 24px 20px;
}

.grp {
  display: grid;
  gap: 8px;
}

.grp-head {
  display: flex;
  align-items: baseline;
  gap: 8px;

  h2,
  label {
    font-size: 14px;
    font-weight: 700;
  }

  .req,
  .opt {
    font-size: 11.5px;
    color: var(--ink-3);
  }

  .count {
    margin-left: auto;
    font-size: 11.5px;
    color: var(--ink-3);
  }
}

.types {
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(230px, 1fr));
  gap: 10px;
}

.type {
  display: flex;
  align-items: flex-start;
  gap: 10px;
  padding: 12px 14px;
  border: 1px solid var(--line);
  border-radius: var(--radius-md);
  background: var(--surface-2);
  text-align: left;
  cursor: pointer;
  transition: border-color 0.2s, background 0.2s;

  .type-ico {
    display: grid;
    place-items: center;
    width: 30px;
    height: 30px;
    flex: none;
    border: 1px solid var(--brand-line);
    border-radius: var(--radius-pill);
    background: var(--brand-tint);
    color: var(--brand);
  }

  strong {
    display: block;
    font-size: 13.5px;
    font-weight: 700;
  }

  em {
    display: block;
    margin-top: 2px;
    font-style: normal;
    color: var(--ink-3);
    font-size: 12px;
    line-height: 1.5;
  }

  &:hover {
    border-color: var(--brand-line);
  }

  &.on {
    border-color: var(--brand);
    background: var(--brand-tint);
  }
}

input[type='text'],
textarea {
  width: 100%;
  min-width: 0;
  padding: 10px 12px;
  border: 1px solid var(--line);
  border-radius: var(--radius-sm);
  background: var(--surface);
  color: var(--ink);
  font-family: inherit;
  font-size: 14px;
  line-height: 1.7;

  &::placeholder {
    color: var(--ink-3);
  }

  &:focus {
    border-color: var(--brand);
    outline: none;
    box-shadow: 0 0 0 3px var(--brand-tint);
  }
}

textarea {
  resize: vertical;
  min-height: 150px;
}

.chips {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
}

.pick {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  height: 32px;
  padding: 0 14px;
  border: 1px solid var(--line);
  border-radius: var(--radius-pill);
  background: var(--surface);
  color: var(--ink-2);
  font-size: 13px;
  cursor: pointer;
  transition: border-color 0.2s, color 0.2s, background 0.2s;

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
    border-color: var(--brand);
    background: var(--brand);
    color: var(--on-brand);
    font-weight: 600;

    em {
      color: var(--on-brand);
      opacity: 0.75;
    }
  }

  &.slim {
    height: 28px;
    padding: 0 12px;
    font-size: 12.5px;
  }
}

.tag-row {
  display: flex;
  gap: 8px;

  input {
    flex: 1;
  }
}

.tag-chip {
  display: inline-flex;
  align-items: center;
  gap: 4px;
  height: 28px;
  padding: 0 4px 0 11px;
  border: 1px solid var(--brand-line);
  border-radius: var(--radius-pill);
  background: var(--brand-tint);
  color: var(--brand);
  font-size: 12.5px;

  button {
    display: grid;
    place-items: center;
    width: 19px;
    height: 19px;
    border: 0;
    border-radius: var(--radius-pill);
    background: none;
    color: inherit;
    cursor: pointer;

    &:hover {
      background: var(--brand);
      color: var(--on-brand);
    }
  }
}

.media-grid {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(104px, 1fr));
  gap: 10px;
}

.media {
  position: relative;
  padding: 0;
  overflow: hidden;
  border: 1px solid var(--line);
  border-radius: var(--radius-md);
  background: var(--surface-3);
  cursor: pointer;
  transition: border-color 0.2s, transform 0.18s var(--ease);

  img {
    width: 100%;
    aspect-ratio: 4 / 3;
    object-fit: cover;
    display: block;
  }

  &:hover {
    border-color: var(--brand-line);
  }

  &:active {
    transform: scale(0.98);
  }

  &.on {
    border-color: var(--brand);
    box-shadow: 0 0 0 2px var(--brand-tint);
  }
}

.media-mark {
  position: absolute;
  top: 6px;
  right: 6px;
  display: grid;
  place-items: center;
  width: 22px;
  height: 22px;
  border-radius: var(--radius-pill);
  background: var(--brand);
  color: var(--on-brand);
}

.field-msg {
  color: var(--ink-3);
  font-size: 12px;
  line-height: 1.6;

  &.err {
    color: var(--trade);
    font-weight: 600;
  }

  &.inline {
    align-self: center;
  }
}

.agree {
  display: flex;
  align-items: flex-start;
  gap: 9px;
  cursor: pointer;

  &.bad .agree-text {
    color: var(--trade);
  }
}

.box {
  display: grid;
  place-items: center;
  width: 20px;
  height: 20px;
  flex: none;
  margin-top: 1px;
  border: 1px solid var(--line-2);
  border-radius: var(--radius-sm);
  color: var(--brand);
  transition: border-color 0.2s, background 0.2s;

  &.on {
    border-color: var(--brand);
    background: var(--brand-tint);
  }
}

.sr {
  position: absolute;
  width: 1px;
  height: 1px;
  overflow: hidden;
  clip-path: inset(50%);

  &:focus-visible + .box {
    outline: 2px solid var(--brand);
    outline-offset: 2px;
  }
}

.agree-text {
  color: var(--ink-2);
  font-size: 12.5px;
  line-height: 1.65;
}

.audit {
  display: flex;
  align-items: flex-start;
  gap: 8px;
  padding: 12px 14px;
  border: 1px solid var(--trade);
  border-radius: var(--radius-md);
  background: var(--trade-tint);
  color: var(--trade);
  font-size: 12.5px;
  line-height: 1.65;

  :deep(svg) {
    flex: none;
    margin-top: 2px;
  }
}

.cp-foot {
  display: grid;
  grid-template-columns: max-content max-content;
  gap: 10px 12px;
  align-items: center;
  padding-top: 18px;
  border-top: 1px solid var(--line);

  .btn[disabled] {
    cursor: not-allowed;
    opacity: 0.6;
  }
}

/* 未开通的上传入口按内容宽度排布，不要撑满整行 */
.grp > .btn {
  justify-self: start;
}

.foot-note {
  grid-column: 1 / -1;
  color: var(--ink-3);
  font-size: 11.5px;
  line-height: 1.6;
}

.unavailable {
  margin-left: 2px;
  padding: 1px 7px;
  border-radius: var(--radius-chip);
  background: var(--surface-3);
  color: var(--ink-3);
  font-size: 10.5px;
  font-weight: 600;
}

.spin {
  animation: spin 0.9s linear infinite;
}

@keyframes spin {
  to {
    transform: rotate(360deg);
  }
}

.cp-side {
  display: grid;
  gap: 16px;
  min-width: 0;
}

.side {
  padding: 16px 18px;

  h2 {
    margin-bottom: 12px;
    font-size: 15px;
    font-weight: 700;
  }
}

.guide {
  display: grid;
  gap: 10px;

  strong {
    font-size: 12.5px;
  }

  p {
    margin-top: 2px;
    color: var(--ink-3);
    font-size: 11.5px;
    line-height: 1.6;
  }
}

.meta-list {
  display: grid;
  gap: 2px;

  li {
    display: flex;
    align-items: baseline;
    justify-content: space-between;
    gap: 10px;
    padding: 6px 0;
    border-bottom: 1px solid var(--line);
    font-size: 12.5px;

    &:last-child {
      border-bottom: 0;
    }

    span {
      flex: none;
      color: var(--ink-3);
    }

    em {
      min-width: 0;
      font-style: normal;
      color: var(--ink-2);
      text-align: right;
      overflow: hidden;
      text-overflow: ellipsis;
      white-space: nowrap;
    }
  }
}

.ask {
  border-color: var(--brand-line);
  background: var(--brand-tint);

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

.sheet-enter-active,
.sheet-leave-active {
  transition: opacity 0.2s var(--ease), transform 0.2s var(--ease);
}

.sheet-enter-from,
.sheet-leave-to {
  opacity: 0;
  transform: translateY(-6px);
}

@media (max-width: 1080px) {
  .cp-cols {
    grid-template-columns: minmax(0, 1fr);
  }
}

@media (max-width: 640px) {
  .cp-form {
    gap: 20px;
    padding: 18px 16px;
  }

  .media-grid {
    grid-template-columns: repeat(auto-fill, minmax(88px, 1fr));
  }

  .cp-foot {
    grid-template-columns: 1fr;

    .btn {
      width: 100%;
    }
  }
}
</style>
