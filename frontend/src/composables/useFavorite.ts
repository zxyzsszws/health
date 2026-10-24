import { ref } from 'vue';
import { listFavorites, setFavorite, type TargetType } from '@/api/community';
import { errorMessage } from '@/api/http';
import { useUserStore } from '@/stores/user';

/**
 * 商品 / 店铺的收藏状态。
 *
 * 后端只有「收藏列表」（`GET /community/user-favorite`），没有单目标的收藏态接口；
 * 因此首屏取第一页（最多 50 条）判断。超过 50 条时更老的目标会显示为未收藏，
 * 点击仍然幂等成功——不要把它当作权威状态。
 */
export function useFavorite(targetType: TargetType, targetId: () => string, limit = 50) {
  const user = useUserStore();
  const active = ref(false);
  const busy = ref(false);
  const error = ref('');

  async function refresh() {
    active.value = false;
    if (!user.loggedIn) return;
    try {
      const page = await listFavorites(targetType, 1, limit);
      active.value = page.records.some((row) => row.targetId === targetId());
    } catch {
      // 收藏态读取失败不影响商品/店铺浏览，点击收藏时再给出真实错误
    }
  }

  /** 返回 true 表示已登录并成功写入；未登录时只提示，不跳转（调用方决定跳转策略）。 */
  async function toggle(): Promise<boolean> {
    if (!user.loggedIn) {
      error.value = '请先登录后收藏';
      return false;
    }
    if (busy.value) return false;
    busy.value = true;
    error.value = '';
    const next = !active.value;
    try {
      await setFavorite(targetType, targetId(), next);
      active.value = next;
      return true;
    } catch (e) {
      error.value = errorMessage(e);
      return false;
    } finally {
      busy.value = false;
    }
  }

  return { active, busy, error, refresh, toggle };
}
