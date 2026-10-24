import { computed, ref } from 'vue';
import { defineStore } from 'pinia';
import { ApiError, errorMessage } from '@/api/http';
import { publishPost, type PublishRequest } from '@/api/community';

const empty = (): PublishRequest => ({ type: 'share', title: '', content: '', topicId: '', tagNames: [], constitution: '', disclosed: false, relatedProducts: [] });
/** 只缓存未提交表单；帖子、评论与互动均由真实服务持久化。 */
export const useCommunityStore = defineStore('community', () => {
  const form = ref(empty());
  const publishing = ref(false);
  const auditError = ref('');
  const hitWords = ref<string[]>([]);
  const invalid = computed(() => form.value.title.trim().length < 6 || form.value.content.trim().length < 20 || !form.value.topicId || !form.value.disclosed);
  function resetForm() { form.value = empty(); auditError.value = ''; hitWords.value = []; }
  async function publish() {
    if (publishing.value || invalid.value) return null;
    publishing.value = true; auditError.value = ''; hitWords.value = [];
    try {
      const result = await publishPost(form.value);
      resetForm(); return result.id;
    } catch (error) {
      auditError.value = errorMessage(error);
      if (error instanceof ApiError && error.code === 4221) hitWords.value = (error.data as { hitWords?: string[] })?.hitWords ?? [];
      return null;
    } finally { publishing.value = false; }
  }
  return { form, publishing, auditError, hitWords, invalid, resetForm, publish };
});
