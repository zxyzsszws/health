<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue';
import Icon from '@/components/Icon.vue';
import AppModal from '@/components/AppModal.vue';
import { useCartStore } from '@/stores/cart';
import { useReveal } from '@/composables/useReveal';
import { confirmAction } from '@/composables/useConfirm';
import { maskPhone } from '@/utils/format';
import { errorMessage } from '@/api/http';
import {
  createAddress,
  deleteAddress,
  listAddresses,
  listRegions,
  regionChain,
  setDefaultAddress,
  updateAddress,
} from '@/api/user-api';
import type { AddressSaveRequest, AddressVO, RegionVO } from '@/types/api';

/**
 * 地址管理（§4.1.4）。
 *
 * <p>新增/编辑原来是页面内展开的一整块表单，会把地址列表推到屏幕外；这里改成弹窗，
 * 列表始终在原地。删除原来是「点一次变红、再点一次才删」的两段式按钮，现在统一走
 * `confirmAction`，文案里带上收件人与地址，避免误删。
 */
useReveal();

const cart = useCartStore();

const list = ref<AddressVO[]>([]);
const loading = ref(false);
const loadError = ref('');
const tags = ['家', '公司', '父母'];

const formOpen = ref(false);
const editingId = ref('');
const submitting = ref(false);
const busyId = ref('');

const form = reactive({
  receiver: '',
  phone: '',
  regionId: '',
  detail: '',
  postcode: '',
  addressTag: '家',
  isDefault: false,
});
const touched = reactive({ receiver: false, phone: false, region: false, detail: false });
const attempted = ref(false);

/** 级联选择器：cols[i] 是第 i 层的候选，picked[i] 是第 i 层选中项。 */
const cols = ref<RegionVO[][]>([]);
const picked = ref<RegionVO[]>([]);
const regionLoading = ref(false);
const regionError = ref('');

const errors = computed(() => {
  const e: Record<string, string> = { receiver: '', phone: '', region: '', detail: '' };
  if (!form.receiver.trim()) e.receiver = '请填写收件人';
  else if (form.receiver.trim().length > 20) e.receiver = '收件人不超过 20 个字符';
  if (!form.phone.trim()) e.phone = '请填写手机号';
  else if (!/^1[3-9]\d{9}$/.test(form.phone.trim())) e.phone = '手机号需为 1 开头的 11 位数字';
  // §4.1.4：regionId 必须存在且 regionLevel ≥ 3，否则服务端 1306
  if (!form.regionId) e.region = '请选择到区/县一级';
  else if ((picked.value[picked.value.length - 1]?.regionLevel ?? 0) < 3) e.region = '请继续选择到区/县一级';
  if (!form.detail.trim()) e.detail = '请填写详细地址';
  else if (form.detail.trim().length < 5) e.detail = '详细地址至少 5 个字符';
  else if (form.detail.trim().length > 255) e.detail = '详细地址不超过 255 个字符';
  return e;
});

const isValid = computed(() => Object.values(errors.value).every((m) => !m));
const regionFullName = computed(() => picked.value.map((r) => r.name).join(' '));
const isEditing = computed(() => editingId.value !== '');
const modalTitle = computed(() => (isEditing.value ? '编辑收货地址' : '新增收货地址'));

function show(key: keyof typeof touched) {
  return (touched[key] || attempted.value) && errors.value[key];
}

function toast(message: string) {
  cart.toast = message;
  window.setTimeout(() => {
    if (cart.toast === message) cart.toast = '';
  }, 2400);
}

async function load() {
  loading.value = true;
  loadError.value = '';
  try {
    list.value = await listAddresses();
  } catch (error) {
    loadError.value = errorMessage(error);
  } finally {
    loading.value = false;
  }
}

function resetForm() {
  form.receiver = '';
  form.phone = '';
  form.regionId = '';
  form.detail = '';
  form.postcode = '';
  form.addressTag = '家';
  form.isDefault = false;
  picked.value = [];
  cols.value = [];
  regionError.value = '';
  touched.receiver = touched.phone = touched.region = touched.detail = false;
  attempted.value = false;
}

async function startAdd() {
  editingId.value = '';
  resetForm();
  formOpen.value = true;
  await loadProvinces();
}

async function startEdit(a: AddressVO) {
  editingId.value = a.id;
  form.receiver = a.receiver;
  form.phone = a.phone;
  form.detail = a.detail;
  form.postcode = a.postcode ?? '';
  form.addressTag = a.addressTag ?? '家';
  form.isDefault = a.isDefault;
  touched.receiver = touched.phone = touched.region = touched.detail = false;
  attempted.value = false;
  formOpen.value = true;
  await loadChain(a.regionId);
}

function closeForm() {
  if (submitting.value) return;
  formOpen.value = false;
  editingId.value = '';
  picked.value = [];
  cols.value = [];
}

// ---------------------------------------------------------------- 级联

async function loadProvinces() {
  regionLoading.value = true;
  regionError.value = '';
  try {
    cols.value = [await listRegions()];
    picked.value = [];
    form.regionId = '';
  } catch (error) {
    regionError.value = errorMessage(error);
  } finally {
    regionLoading.value = false;
  }
}

/** 编辑时按 `/chain` 回填每一层，避免用户从头点一遍。 */
async function loadChain(regionId: string) {
  regionLoading.value = true;
  regionError.value = '';
  try {
    const chain = await regionChain(regionId);
    const nextCols: RegionVO[][] = [await listRegions()];
    for (let i = 1; i < chain.length; i += 1) {
      nextCols.push(await listRegions(chain[i - 1].id));
    }
    cols.value = nextCols;
    picked.value = chain;
    form.regionId = regionId;
  } catch (error) {
    // 回填失败不阻塞编辑：退回省一级让用户重新选
    regionError.value = errorMessage(error);
    await loadProvinces();
  } finally {
    regionLoading.value = false;
  }
}

async function pickLevel(level: number, region: RegionVO) {
  picked.value = [...picked.value.slice(0, level), region];
  cols.value = cols.value.slice(0, level + 1);
  form.regionId = region.id;
  touched.region = true;
  regionError.value = '';
  regionLoading.value = true;
  try {
    const children = await listRegions(region.id);
    if (children.length) {
      cols.value = [...cols.value, children];
    } else {
      // 叶子节点：当前选择即为 regionId，但必须 ≥ 3 级才算完整地址
      form.regionId = region.id;
    }
  } catch (error) {
    regionError.value = errorMessage(error);
  } finally {
    regionLoading.value = false;
  }
}

function pickRegion(level: number, event: Event) {
  const id = (event.target as HTMLSelectElement).value;
  const region = cols.value[level]?.find((r) => r.id === id);
  if (region) void pickLevel(level, region);
}

// ---------------------------------------------------------------- 提交

function payload(): AddressSaveRequest {
  return {
    receiver: form.receiver.trim(),
    phone: form.phone.trim(),
    regionId: form.regionId,
    detail: form.detail.trim(),
    postcode: form.postcode.trim() || undefined,
    addressTag: form.addressTag.trim() || undefined,
    isDefault: form.isDefault,
  };
}

async function submit() {
  attempted.value = true;
  if (!isValid.value) return;
  submitting.value = true;
  try {
    if (isEditing.value) {
      const updated = await updateAddress(editingId.value, payload());
      list.value = list.value.map((a) => (a.id === updated.id ? updated : a));
      toast('地址已更新');
    } else {
      await createAddress(payload());
      toast('地址已添加');
    }
    await load(); // 默认地址的互斥由服务端事务保证，重新拉一次最省心
    formOpen.value = false;
    editingId.value = '';
  } catch (error) {
    toast(errorMessage(error));
  } finally {
    submitting.value = false;
  }
}

async function makeDefault(id: string) {
  busyId.value = id;
  try {
    await setDefaultAddress(id);
    await load();
    toast('已设为默认地址');
  } catch (error) {
    toast(errorMessage(error));
  } finally {
    busyId.value = '';
  }
}

async function askDel(a: AddressVO) {
  const ok = await confirmAction({
    title: '删除这个收货地址？',
    body: `${a.receiver} ${maskPhone(a.phone)}`,
    detail: `${a.regionFullName} ${a.detail}${a.isDefault ? '（当前默认地址）' : ''}。删除后不可撤销，未下单的结算页需重新选择地址。`,
    confirmText: '删除地址',
    danger: true,
  });
  if (!ok) return;
  busyId.value = a.id;
  try {
    await deleteAddress(a.id);
    await load();
    toast('地址已删除');
  } catch (error) {
    toast(errorMessage(error));
  } finally {
    busyId.value = '';
  }
}

onMounted(load);
</script>

<template>
  <div class="adr">
    <div class="sec-head">
      <div>
        <h1>地址管理</h1>
        <p>共 <b class="num">{{ list.length }}</b> 个收货地址，默认地址用于下单。</p>
      </div>
      <button class="btn primary sm" type="button" @click="startAdd">
        <Icon name="plus" :size="14" />新增地址
      </button>
    </div>

    <p v-if="loadError" class="load-error" role="alert">
      <Icon name="warning-circle" :size="14" />{{ loadError }}
      <button class="lnk" type="button" @click="load">重试</button>
    </p>

    <div v-if="loading" class="card pad" role="status">正在加载收货地址…</div>

    <div v-else class="adr-grid">
      <article v-for="a in list" :key="a.id" class="card acard">
        <header class="ac-head">
          <p class="ac-name">
            {{ a.receiver }}
            <span class="ac-phone num">{{ maskPhone(a.phone) }}</span>
          </p>
          <span v-if="a.addressTag" class="chip">{{ a.addressTag }}</span>
          <span v-if="a.isDefault" class="tag-jade def-badge">默认</span>
        </header>
        <p class="ac-addr">{{ a.regionFullName }} {{ a.detail }}</p>
        <footer class="ac-foot hairline-top">
          <button class="lnk" type="button" :disabled="busyId === a.id" @click="startEdit(a)">编辑</button>
          <button
            class="lnk"
            type="button"
            :disabled="a.isDefault || busyId === a.id"
            @click="makeDefault(a.id)"
          >
            {{ a.isDefault ? '当前默认' : '设为默认' }}
          </button>
          <button
            class="lnk del"
            type="button"
            :disabled="busyId === a.id"
            @click="askDel(a)"
          >
            {{ busyId === a.id ? '处理中…' : '删除' }}
          </button>
        </footer>
      </article>
    </div>

    <div v-if="!loading && !list.length && !loadError" class="empty adr-empty">
      <Icon name="map-pin" :size="30" />
      <strong>还没有收货地址</strong>
      <span>添加一个地址，下单时可直接选择。</span>
      <button class="btn primary sm" type="button" @click="startAdd">新增第一个收货地址</button>
    </div>

    <AppModal
      :open="formOpen"
      :title="modalTitle"
      description="地址会保存到账号，换设备登录同样可见。"
      size="md"
      :close-on-overlay="!submitting"
      @close="closeForm"
    >
      <form class="aform" @submit.prevent="submit">
        <div class="field">
          <label for="ad-name">收件人</label>
          <input
            id="ad-name"
            v-model="form.receiver"
            type="text"
            maxlength="20"
            :aria-invalid="!!show('receiver')"
            :aria-describedby="show('receiver') ? 'ad-name-err' : undefined"
            :class="{ bad: show('receiver') }"
            @blur="touched.receiver = true"
          />
          <p v-if="show('receiver')" id="ad-name-err" class="err">{{ errors.receiver }}</p>
        </div>

        <div class="field">
          <label for="ad-phone">手机号</label>
          <input
            id="ad-phone"
            v-model="form.phone"
            type="tel"
            inputmode="numeric"
            maxlength="11"
            :aria-invalid="!!show('phone')"
            :aria-describedby="show('phone') ? 'ad-phone-err' : undefined"
            :class="{ bad: show('phone') }"
            @blur="touched.phone = true"
          />
          <p v-if="show('phone')" id="ad-phone-err" class="err">{{ errors.phone }}</p>
        </div>

        <div class="field">
          <span class="lbl">所在地区</span>
          <div class="region-row">
            <select
              v-for="(col, level) in cols"
              :key="level"
              :value="picked[level]?.id ?? ''"
              :aria-label="`第 ${level + 1} 级行政区`"
              :disabled="regionLoading"
              @change="pickRegion(level, $event)"
            >
              <option value="" disabled>
                {{ ['省份', '城市', '区/县', '街道'][level] ?? `第 ${level + 1} 级` }}
              </option>
              <option v-for="r in col" :key="r.id" :value="r.id">{{ r.name }}</option>
            </select>
            <span v-if="regionLoading" class="region-loading">加载中…</span>
          </div>
          <p v-if="regionError" class="err">{{ regionError }}</p>
          <p v-else-if="show('region')" class="err">{{ errors.region }}</p>
          <p v-else-if="regionFullName" class="picked-region">{{ regionFullName }}</p>
          <p v-else class="hint">请逐级选择到区/县一级，街道可选。</p>
        </div>

        <div class="field">
          <label for="ad-detail">详细地址</label>
          <input
            id="ad-detail"
            v-model="form.detail"
            type="text"
            maxlength="255"
            placeholder="街道、门牌号、单元与房间"
            :aria-invalid="!!show('detail')"
            :aria-describedby="show('detail') ? 'ad-detail-err' : undefined"
            :class="{ bad: show('detail') }"
            @blur="touched.detail = true"
          />
          <p v-if="show('detail')" id="ad-detail-err" class="err">{{ errors.detail }}</p>
        </div>

        <div class="field">
          <label for="ad-postcode">邮政编码（可选）</label>
          <input id="ad-postcode" v-model="form.postcode" type="text" maxlength="12" inputmode="numeric" />
        </div>

        <div class="field">
          <span class="lbl">标签</span>
          <div class="tag-pick" role="group" aria-label="地址标签">
            <button
              v-for="t in tags"
              :key="t"
              type="button"
              :class="{ on: form.addressTag === t }"
              :aria-pressed="form.addressTag === t"
              @click="form.addressTag = t"
            >
              {{ t }}
            </button>
          </div>
        </div>

        <label class="def-toggle">
          <input v-model="form.isDefault" type="checkbox" />
          <span>设为默认收货地址</span>
        </label>
      </form>
      <template #footer>
        <button class="btn ghost sm" type="button" :disabled="submitting" @click="closeForm">取消</button>
        <button class="btn primary sm" type="button" :disabled="submitting" @click="submit">
          {{ submitting ? '保存中…' : '保存地址' }}
        </button>
      </template>
    </AppModal>
  </div>
</template>

<style scoped lang="scss">
.adr {
  display: grid;
  gap: 14px;
}

.sec-head {
  display: flex;
  align-items: flex-end;
  justify-content: space-between;
  gap: 16px;
  flex-wrap: wrap;

  h1 {
    font-size: 22px;
    font-weight: 700;
    letter-spacing: -0.02em;
  }

  p {
    margin-top: 4px;
    color: var(--ink-3);
    font-size: 13px;

    b {
      color: var(--ink);
      font-weight: 700;
    }
  }
}

.load-error {
  display: flex;
  align-items: center;
  gap: 6px;
  color: var(--trade);
  font-size: 12.5px;

  .lnk {
    border: 0;
    background: none;
    color: var(--brand);
    font-size: 12.5px;
    cursor: pointer;
    text-decoration: underline;
  }
}

.card.pad {
  padding: 16px 18px;
  color: var(--ink-3);
  font-size: 12.5px;
}

.adr-grid {
  display: grid;
  grid-template-columns: repeat(2, 1fr);
  gap: 14px;
  align-items: start;
}

.acard {
  padding: 16px 18px;
  display: grid;
  gap: 8px;
}

.ac-head {
  display: flex;
  align-items: center;
  gap: 10px;
  flex-wrap: wrap;

  .ac-name {
    font-size: 15px;
    font-weight: 700;
  }

  .ac-phone {
    margin-left: 8px;
    font-size: 13px;
    font-weight: 400;
    color: var(--ink-2);
  }

  .def-badge {
    margin-left: auto;
    display: inline-block;
    padding: 1px 8px;
    border-radius: var(--radius-chip);
    font-size: 11.5px;
    font-weight: 700;
  }
}

.ac-addr {
  color: var(--ink-2);
  font-size: 13px;
  line-height: 1.6;
}

.ac-foot {
  display: flex;
  gap: 16px;
  padding-top: 10px;

  .lnk {
    border: 0;
    background: none;
    color: var(--ink-2);
    font-size: 13px;
    cursor: pointer;

    &:hover {
      color: var(--brand);
    }

    &:disabled {
      color: var(--ink-3);
      cursor: default;
    }

    &.del:hover {
      color: var(--trade);
    }
  }
}

/* 弹窗内的表单：只有它自己滚动，弹窗高度不会随错误提示跳动 */
.aform {
  display: grid;
  gap: 0;
}

.field {
  margin-bottom: 12px;

  label,
  .lbl {
    display: block;
    margin-bottom: 5px;
    color: var(--ink-2);
    font-size: 13px;
    font-weight: 600;
  }

  input,
  select {
    width: 100%;
    height: 38px;
    padding: 0 12px;
    border: 1px solid var(--line-2);
    border-radius: var(--radius-pill);
    background: var(--surface-2);
    color: var(--ink);
    font-size: 14px;

    &::placeholder {
      color: var(--ink-3);
    }

    &:focus-visible {
      border-color: var(--brand);
      outline: none;
    }

    &.bad {
      border-color: var(--trade);
    }
  }

  .err {
    margin-top: 5px;
    color: var(--trade);
    font-size: 12px;
  }

  .hint {
    margin-top: 5px;
    color: var(--ink-3);
    font-size: 11.5px;
  }

  .picked-region {
    margin-top: 5px;
    color: var(--ink-2);
    font-size: 12px;
  }
}

.region-row {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;

  select {
    flex: 1 1 140px;
    width: auto;
  }
}

.region-loading {
  align-self: center;
  color: var(--ink-3);
  font-size: 11.5px;
}

.tag-pick {
  display: flex;
  gap: 8px;

  button {
    padding: 5px 16px;
    border: 1px solid var(--line);
    border-radius: var(--radius-pill);
    background: var(--surface-2);
    color: var(--ink-2);
    font-size: 13px;
    cursor: pointer;

    &:hover {
      border-color: var(--brand-line);
      color: var(--brand);
    }

    &.on {
      background: var(--brand);
      border-color: var(--brand);
      color: var(--on-brand);
      font-weight: 600;
    }
  }
}

.def-toggle {
  display: inline-flex;
  align-items: center;
  gap: 8px;
  margin-bottom: 4px;
  color: var(--ink-2);
  font-size: 13px;
  cursor: pointer;
}

.adr-empty {
  border: 1px dashed var(--line-2);
  border-radius: var(--radius-card);
  background: var(--surface);
}

@media (max-width: 860px) {
  .adr-grid {
    grid-template-columns: 1fr;
  }
}
</style>
