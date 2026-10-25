<script setup lang="ts">
/**
 * 健康档案（`/health/profile`）。
 *
 * <p>从原 HealthProfile 单页拆出：这里只有档案本体（基本信息 + 病史）与编辑表单，
 * 不再和趋势图、体征明细、报告、方案挤在同一页。
 */
import { onMounted, reactive, ref } from 'vue';
import Icon from '@/components/Icon.vue';
import * as api from '@/api/health';
import { errorMessage } from '@/api/http';
import type { HealthProfile } from '@/types/health';
import { useUserStore } from '@/stores/user';

const user = useUserStore();
const profile = ref<HealthProfile | null>(null);
const loading = ref(true);
const loadError = ref('');
const editing = ref(false);
const saving = ref(false);
const saveError = ref('');

async function load() {
  loading.value = true;
  loadError.value = '';
  try {
    profile.value = await api.getHealthProfile();
  } catch (e) {
    loadError.value = errorMessage(e);
  } finally {
    loading.value = false;
  }
}

const form = reactive({
  gender: 0,
  heightCm: '',
  targetWeightKg: '',
  bloodType: '',
  allergies: '',
  chronic: '',
  medical: '',
});

function openForm() {
  const p = profile.value;
  Object.assign(form, {
    gender: p?.gender ?? 0,
    heightCm: p?.heightCm ?? '',
    targetWeightKg: p?.targetWeightKg ?? '',
    bloodType: p?.bloodType ?? '',
    allergies: p?.allergyHistory?.join('\n') ?? '',
    chronic: p?.chronicDisease?.join('\n') ?? '',
    medical: p?.medicalHistory?.join('\n') ?? '',
  });
  saveError.value = '';
  editing.value = true;
}

function history(value: string) {
  const items = value.split(/\n/).map((s) => s.trim()).filter(Boolean);
  if (items.length > 50 || items.some((s) => s.length > 64)) {
    throw new Error('每类病史最多 50 项，每项最多 64 字');
  }
  return items;
}

async function save() {
  saving.value = true;
  saveError.value = '';
  try {
    const body = {
      gender: form.gender,
      heightCm: form.heightCm || null,
      targetWeightKg: form.targetWeightKg || null,
      bloodType: form.bloodType || null,
      allergyHistory: history(form.allergies),
      chronicDisease: history(form.chronic),
      medicalHistory: history(form.medical),
    };
    profile.value = await (profile.value
      ? api.updateHealthProfile(body)
      : api.createHealthProfile(body));
    editing.value = false;
  } catch (e) {
    saveError.value = errorMessage(e);
  } finally {
    saving.value = false;
  }
}

onMounted(load);

const active = () => profile.value?.status === 'active';
</script>

<template>
  <div class="prof">
    <p v-if="loading" class="card pad" role="status">正在加载健康档案…</p>
    <p v-else-if="loadError" class="card pad err" role="alert">
      {{ loadError }}
      <button class="btn ghost sm" type="button" @click="load">重试</button>
    </p>

    <template v-else>
      <section class="card head">
        <div class="id">
          <span class="avatar">
            <img v-if="user.profile?.avatarUrl" :src="user.profile.avatarUrl" alt="" />
            <template v-else>{{ (user.nickname || '我').slice(0, 1) }}</template>
          </span>
          <div class="id-main">
            <h2>{{ user.nickname || '我的健康档案' }}</h2>
            <p v-if="profile" class="meta">
              {{ profile.age == null ? '年龄未填写' : `${profile.age} 岁` }} ·
              {{ ['未知', '男', '女'][profile.gender ?? 0] }} ·
              {{ profile.bloodType || '血型未填写' }}
            </p>
            <p v-else class="meta">尚未建档。创建后可记录体征、录入体检报告并接收调理方案。</p>
            <p v-if="profile" class="chips">
              <span class="chip">身高 {{ profile.heightCm ?? '—' }} cm</span>
              <span class="chip">目标体重 {{ profile.targetWeightKg ?? '—' }} kg</span>
              <span class="chip">当前体重 {{ profile.currentWeightKg ?? '—' }} kg</span>
              <span class="chip tag-jade">体质 {{ profile.mainConstitution || '尚未判定' }}</span>
            </p>
          </div>
        </div>
        <div class="acts">
          <button class="btn primary sm" type="button" @click="openForm">
            {{ profile ? '编辑档案' : '创建档案' }}
          </button>
          <RouterLink to="/health/assessment" class="btn ghost sm">体质自评</RouterLink>
        </div>
      </section>

      <p v-if="profile && !active()" class="card pad">
        <Icon name="warning-circle" :size="15" />
        档案状态为「{{ profile.status }}」，体征与报告的写入由服务端校验。
      </p>

      <form v-if="editing" class="card block form" @submit.prevent="save">
        <header class="block-head">
          <h2>{{ profile ? '编辑健康档案' : '创建健康档案' }}</h2>
          <button type="button" class="btn ghost sm" :disabled="saving" @click="editing = false">取消</button>
        </header>
        <div class="grid">
          <label>性别
            <select v-model.number="form.gender">
              <option :value="0">未知</option>
              <option :value="1">男</option>
              <option :value="2">女</option>
            </select>
          </label>
          <label>身高（cm）<input v-model="form.heightCm" type="number" min="30" max="250" step="0.1" /></label>
          <label>目标体重（kg）<input v-model="form.targetWeightKg" type="number" min="10" max="500" step="0.01" /></label>
          <label>血型
            <select v-model="form.bloodType">
              <option value="">未填写 / 保留原值</option>
              <option v-for="b in ['A', 'B', 'AB', 'O']" :key="b">{{ b }}</option>
            </select>
          </label>
        </div>
        <label>过敏史（每行一项）<textarea v-model="form.allergies" rows="3" /></label>
        <label>慢性病史（每行一项）<textarea v-model="form.chronic" rows="3" /></label>
        <label>既往病史（每行一项）<textarea v-model="form.medical" rows="3" /></label>
        <p class="note">数值与血型留空保留原值；清空病史文本可清除该类病史。体质结果仅由分析流程生成。</p>
        <p v-if="saveError" class="err" role="alert">{{ saveError }}</p>
        <div class="foot">
          <button class="btn primary sm" :disabled="saving">{{ saving ? '保存中…' : '保存档案' }}</button>
        </div>
      </form>

      <section v-if="profile" class="card block">
        <header class="block-head"><h2>病史记录</h2></header>
        <dl class="hist">
          <div><dt>过敏史</dt><dd>{{ profile.allergyHistory?.join('、') || '未记录' }}</dd></div>
          <div><dt>慢性病史</dt><dd>{{ profile.chronicDisease?.join('、') || '未记录' }}</dd></div>
          <div><dt>既往病史</dt><dd>{{ profile.medicalHistory?.join('、') || '未记录' }}</dd></div>
        </dl>
        <p class="note">
          档案创建 {{ profile.createdAt }}，最近更新 {{ profile.updatedAt }}。体质来源
          {{ profile.constitutionSource || '尚无' }}{{ profile.constitutionAt ? `（${profile.constitutionAt}）` : '' }}。
        </p>
      </section>

      <div class="next">
        <RouterLink to="/health/vitals" class="card next-card">
          <Icon name="pulse" :size="18" /><span>记录体征</span>
          <em>手工录入血压、血糖、体重等读数</em>
        </RouterLink>
        <RouterLink to="/health/reports" class="card next-card">
          <Icon name="list-checks" :size="18" /><span>录入体检报告</span>
          <em>手工录入指标项，查看异常解读</em>
        </RouterLink>
        <RouterLink to="/health/plan" class="card next-card">
          <Icon name="leaf" :size="18" /><span>调理方案</span>
          <em>体质自评生成的建议与关联商品</em>
        </RouterLink>
      </div>
    </template>
  </div>
</template>

<style scoped lang="scss">
.prof {
  display: grid;
  gap: 16px;
}

.card.pad {
  display: flex;
  align-items: center;
  gap: 8px;
  padding: 14px 18px;
  color: var(--ink-3);
  font-size: 12.5px;

  &.err {
    color: var(--trade);
  }
}

.head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 18px;
  flex-wrap: wrap;
  padding: 18px 20px;
}

.id {
  display: flex;
  align-items: center;
  gap: 14px;
  min-width: 0;

  .avatar {
    display: grid;
    place-items: center;
    flex: none;
    width: 52px;
    height: 52px;
    border-radius: var(--radius-pill);
    background: var(--brand);
    color: var(--on-brand);
    font-size: 22px;
    font-weight: 700;
    overflow: hidden;

    img {
      width: 100%;
      height: 100%;
      object-fit: cover;
    }
  }

  h2 {
    font-size: 19px;
    font-weight: 700;
  }

  .meta {
    margin-top: 2px;
    color: var(--ink-3);
    font-size: 12.5px;
  }

  .chips {
    display: flex;
    flex-wrap: wrap;
    gap: 6px;
    margin-top: 6px;
  }
}

.acts {
  display: flex;
  gap: 8px;
  flex-wrap: wrap;
}

.block {
  padding: 18px 20px;
}

.block-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 14px;
  margin-bottom: 14px;

  h2 {
    font-size: 16px;
    font-weight: 700;
  }
}

.form {
  display: grid;
  gap: 12px;
  border-color: var(--brand-line);

  label {
    display: grid;
    gap: 5px;
    color: var(--ink-2);
    font-size: 13px;
  }

  input,
  select,
  textarea {
    width: 100%;
    padding: 8px 12px;
    border: 1px solid var(--line-2);
    border-radius: var(--radius-sm);
    background: var(--surface-2);
    color: var(--ink);
    font-size: 13.5px;
  }

  .foot {
    display: flex;
    justify-content: flex-end;
  }
}

.grid {
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(160px, 1fr));
  gap: 12px;
}

.note {
  color: var(--ink-3);
  font-size: 11.5px;
  line-height: 1.7;
}

.err {
  color: var(--trade);
  font-size: 12.5px;
}

.hist {
  display: grid;
  gap: 10px;

  div {
    display: grid;
    grid-template-columns: 84px minmax(0, 1fr);
    gap: 12px;
    padding-bottom: 10px;
    border-bottom: 1px solid var(--line);

    &:last-child {
      border-bottom: 0;
      padding-bottom: 0;
    }
  }

  dt {
    color: var(--ink-3);
    font-size: 12.5px;
  }

  dd {
    margin: 0;
    color: var(--ink-2);
    font-size: 13px;
    line-height: 1.7;
  }
}

.next {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  gap: 12px;
}

.next-card {
  display: grid;
  gap: 4px;
  padding: 14px 16px;
  color: var(--ink-2);

  :deep(svg) {
    color: var(--brand);
  }

  span {
    font-size: 13.5px;
    font-weight: 600;
    color: var(--ink);
  }

  em {
    color: var(--ink-3);
    font-size: 11.5px;
    font-style: normal;
    line-height: 1.5;
  }

  &:hover {
    border-color: var(--brand-line);
  }
}

@media (max-width: 720px) {
  .next {
    grid-template-columns: 1fr;
  }
}
</style>
