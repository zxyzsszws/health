import { computed, ref } from 'vue';
import { defineStore } from 'pinia';
import {
  bannedClaims,
  findPost,
  postLimits,
  posts as seedPosts,
  type Post,
  type PostDetail,
} from '@/api/community';
import { carePlan } from '@/api/health';
import { useUserStore } from './user';

export interface ComposeForm {
  type: 'share' | 'qa';
  title: string;
  content: string;
  topic: string;
  tags: string[];
  media: { src: string; alt: string }[];
  constitution: string;
  disclosed: boolean;
}

export type FormField = 'title' | 'content' | 'topic' | 'disclosed';

const emptyForm = (): ComposeForm => ({
  type: 'share',
  title: '',
  content: '',
  topic: '',
  tags: [],
  media: [],
  constitution: carePlan.constitution,
  disclosed: false,
});

const sleep = (ms: number) => new Promise<void>((r) => setTimeout(r, ms));

export const useCommunityStore = defineStore('community', () => {
  const user = useUserStore();

  /** 本会话内存中的自建帖子，顺序即信息流顺序 */
  const authored = ref<Post[]>([]);
  const form = ref<ComposeForm>(emptyForm());
  const publishing = ref(false);
  const auditError = ref('');

  const allPosts = computed(() => [...authored.value, ...seedPosts]);
  const localCount = computed(() => authored.value.length);

  const titleLen = computed(() => form.value.title.trim().length);
  const bodyLen = computed(() => form.value.content.trim().length);

  const errors = computed<Partial<Record<FormField, string>>>(() => {
    const e: Partial<Record<FormField, string>> = {};
    if (!titleLen.value) e.title = '请填写标题';
    else if (titleLen.value < postLimits.titleMin) e.title = `标题至少 ${postLimits.titleMin} 个字，当前 ${titleLen.value} 个`;
    if (!bodyLen.value) e.content = '写下你的条件与观察，哪怕只有两行';
    else if (bodyLen.value < postLimits.bodyMin) e.content = `正文至少 ${postLimits.bodyMin} 字，当前 ${bodyLen.value} 字`;
    if (!form.value.topic) e.topic = '选择一个话题，方便同类情况的人找到';
    if (!form.value.disclosed) e.disclosed = '发布前请确认内容声明';
    return e;
  });

  const invalid = computed(() => Object.keys(errors.value).length > 0);

  function claimsIn(text: string) {
    return bannedClaims.filter((word) => text.includes(word));
  }

  /** 自建帖子的补充标签，发布时与帖子一并生成 */
  const localExtras: Record<string, { tags: string[] }> = {};

  function detailFor(id: string): PostDetail | undefined {
    const local = authored.value.find((p) => p.id === id);
    if (!local) return findPost(id);
    return {
      ...local,
      paras: local.content
        .split(/\n+/)
        .map((s) => s.trim())
        .filter(Boolean),
      views: 0,
      favCount: 0,
      related: [],
      tags: localExtras[id]?.tags ?? [local.topic],
    };
  }

  function resetForm() {
    form.value = emptyForm();
    auditError.value = '';
  }

  let seq = 0;

  async function publish(): Promise<string | null> {
    if (invalid.value || publishing.value) return null;
    publishing.value = true;
    auditError.value = '';
    await sleep(640);

    const hits = [...claimsIn(form.value.title), ...claimsIn(form.value.content)];
    publishing.value = false;
    if (hits.length) {
      auditError.value = `审核未通过：内容出现「${[...new Set(hits)].join('、')}」。社区只收录自记观察，不给出疗效结论，请改写为具体现象与持续天数。`;
      return null;
    }

    seq += 1;
    const id = `p-me${seq}`;
    const tags = form.value.tags.length ? form.value.tags : [form.value.topic];
    localExtras[id] = { tags };
    const post: Post = {
      id,
      type: form.value.type,
      title: form.value.title.trim(),
      content: form.value.content.trim(),
      author: {
        name: user.nickname,
        initials: user.nickname.slice(0, 1),
        tag: form.value.constitution,
      },
      createdAt: '刚刚',
      likes: 0,
      comments: 0,
      media: [...form.value.media],
      topic: form.value.topic,
      local: true,
    };
    authored.value = [post, ...authored.value];
    resetForm();
    return id;
  }

  return {
    authored,
    allPosts,
    localCount,
    form,
    publishing,
    auditError,
    titleLen,
    bodyLen,
    errors,
    invalid,
    detailFor,
    publish,
    resetForm,
  };
});
