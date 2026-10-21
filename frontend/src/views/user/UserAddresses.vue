<script setup lang="ts">
import { computed, reactive, ref } from 'vue';
import Icon from '@/components/Icon.vue';
import { addresses } from '@/api/user';
import { useCartStore } from '@/stores/cart';
import { useReveal } from '@/composables/useReveal';
import { maskPhone } from '@/utils/format';
import type { Address } from '@/types/user';

useReveal();

const cart = useCartStore();

const list = ref<Address[]>(addresses.map((a) => ({ ...a })));
const tags = ['家', '公司', '父母'];

type Mode = 'idle' | 'add' | 'edit';
const mode = ref<Mode>('idle');
const editingId = ref('');
const submitting = ref(false);
const confirmDel = ref('');

const form = reactive({ name: '', phone: '', region: '', detail: '', tag: '家' });
const touched = reactive({ name: false, phone: false, region: false, detail: false });
const attempted = ref(false);

const errors = computed(() => {
  const e: Record<string, string> = { name: '', phone: '', region: '', detail: '' };
  if (!form.name.trim()) e.name = '请填写收件人';
  else if (form.name.length > 20) e.name = '收件人不超过 20 个字符';
  if (!form.phone.trim()) e.phone = '请填写手机号';
  else if (!/^1\d{10}$/.test(form.phone.trim())) e.phone = '手机号需为 1 开头的 11 位数字';
  if (!form.region.trim()) e.region = '请填写所在地区';
  if (!form.detail.trim()) e.detail = '请填写详细地址';
  else if (form.detail.trim().length < 5) e.detail = '详细地址至少 5 个字符';
  return e;
});

const isValid = computed(() => Object.values(errors.value).every((m) => !m));

function show(key: keyof typeof touched) {
  return (touched[key] || attempted.value) && errors.value[key];
}

function resetForm() {
  form.name = '';
  form.phone = '';
  form.region = '';
  form.detail = '';
  form.tag = '家';
  touched.name = touched.phone = touched.region = touched.detail = false;
  attempted.value = false;
}

function startAdd() {
  if (mode.value === 'add') {
    mode.value = 'idle';
    return;
  }
  editingId.value = '';
  resetForm();
  mode.value = 'add';
}

function startEdit(a: Address) {
  editingId.value = a.id;
  form.name = a.name;
  form.phone = a.phone;
  form.region = a.region;
  form.detail = a.detail;
  form.tag = a.tag;
  touched.name = touched.phone = touched.region = touched.detail = false;
  attempted.value = false;
  mode.value = 'edit';
}

function closeForm() {
  mode.value = 'idle';
  editingId.value = '';
}

function submit() {
  attempted.value = true;
  if (!isValid.value) return;
  submitting.value = true;
  window.setTimeout(() => {
    if (mode.value === 'edit') {
      const hit = list.value.find((a) => a.id === editingId.value);
      if (hit) Object.assign(hit, { ...form });
    } else {
      list.value.push({ id: `ad-${Date.now()}`, isDefault: !list.value.length, ...form });
    }
    submitting.value = false;
    closeForm();
    cart.toast = '地址已在本机演示中保存，不会真实提交';
    window.setTimeout(() => (cart.toast = ''), 2200);
  }, 500);
}

function setDefault(id: string) {
  list.value.forEach((a) => (a.isDefault = a.id === id));
}

function askDel(id: string) {
  if (confirmDel.value === id) {
    list.value = list.value.filter((a) => a.id !== id);
    if (!list.value.some((a) => a.isDefault) && list.value.length) list.value[0].isDefault = true;
    confirmDel.value = '';
    return;
  }
  confirmDel.value = id;
  window.setTimeout(() => {
    if (confirmDel.value === id) confirmDel.value = '';
  }, 3000);
}
</script>

<template>
  <div class="adr">
    <div class="sec-head">
      <div>
        <h1>地址管理</h1>
        <p>共 <b class="num">{{ list.length }}</b> 个收货地址，默认地址用于下单。</p>
      </div>
      <button class="btn primary sm" type="button" @click="startAdd">
        <Icon :name="mode === 'add' ? 'x' : 'plus'" :size="14" />{{ mode === 'add' ? '取消新增' : '新增地址' }}
      </button>
    </div>

    <div class="adr-grid">
      <section v-if="mode !== 'idle'" class="card aform">
        <h2>{{ mode === 'edit' ? '编辑地址' : '新增地址' }}</h2>

        <div class="field">
          <label for="ad-name">收件人</label>
          <input
            id="ad-name"
            v-model="form.name"
            type="text"
            maxlength="20"
            :aria-invalid="!!show('name')"
            :aria-describedby="show('name') ? 'ad-name-err' : undefined"
            :class="{ bad: show('name') }"
            @blur="touched.name = true"
          />
          <p v-if="show('name')" id="ad-name-err" class="err">{{ errors.name }}</p>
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
          <label for="ad-region">所在地区</label>
          <input
            id="ad-region"
            v-model="form.region"
            type="text"
            placeholder="例如 浙江省 杭州市 西湖区"
            :aria-invalid="!!show('region')"
            :aria-describedby="show('region') ? 'ad-region-err' : undefined"
            :class="{ bad: show('region') }"
            @blur="touched.region = true"
          />
          <p v-if="show('region')" id="ad-region-err" class="err">{{ errors.region }}</p>
        </div>

        <div class="field">
          <label for="ad-detail">详细地址</label>
          <input
            id="ad-detail"
            v-model="form.detail"
            type="text"
            placeholder="街道、门牌号、单元与房间"
            :aria-invalid="!!show('detail')"
            :aria-describedby="show('detail') ? 'ad-detail-err' : undefined"
            :class="{ bad: show('detail') }"
            @blur="touched.detail = true"
          />
          <p v-if="show('detail')" id="ad-detail-err" class="err">{{ errors.detail }}</p>
        </div>

        <div class="field">
          <span class="lbl">标签</span>
          <div class="tag-pick" role="group" aria-label="地址标签">
            <button
              v-for="t in tags"
              :key="t"
              type="button"
              :class="{ on: form.tag === t }"
              :aria-pressed="form.tag === t"
              @click="form.tag = t"
            >
              {{ t }}
            </button>
          </div>
        </div>

        <div class="form-foot">
          <p class="note">演示环境不会真实保存</p>
          <div class="fbtns">
            <button class="btn ghost sm" type="button" @click="closeForm">取消</button>
            <button class="btn primary sm" type="button" :disabled="submitting" @click="submit">
              {{ submitting ? '保存中' : '保存地址' }}
            </button>
          </div>
        </div>
      </section>

      <article v-for="a in list" :key="a.id" class="card acard">
        <header class="ac-head">
          <p class="ac-name">
            {{ a.name }}
            <span class="ac-phone num">{{ maskPhone(a.phone) }}</span>
          </p>
          <span class="chip">{{ a.tag }}</span>
          <span v-if="a.isDefault" class="tag-jade def-badge">默认</span>
        </header>
        <p class="ac-addr">{{ a.region }} {{ a.detail }}</p>
        <footer class="ac-foot hairline-top">
          <button class="lnk" type="button" @click="startEdit(a)">编辑</button>
          <button class="lnk" type="button" :disabled="a.isDefault" @click="setDefault(a.id)">
            {{ a.isDefault ? '当前默认' : '设为默认' }}
          </button>
          <button
            class="lnk del"
            :class="{ warn: confirmDel === a.id }"
            type="button"
            @click="askDel(a.id)"
          >
            {{ confirmDel === a.id ? '确认删除' : '删除' }}
          </button>
        </footer>
      </article>
    </div>

    <div v-if="!list.length" class="empty adr-empty">
      <Icon name="map-pin" :size="30" />
      <strong>还没有收货地址</strong>
      <span>添加一个地址，下单时可直接选择。</span>
      <button class="btn primary sm" type="button" @click="startAdd">新增第一个收货地址</button>
    </div>
  </div>
</template>

<style scoped lang="scss">
.adr {
  display: grid;
  gap: 14px;
}

.sec-head {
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

    &.warn {
      color: var(--trade);
      font-weight: 600;
    }
  }
}

.aform {
  padding: 18px 20px;
  border-color: var(--brand-line);
  grid-column: span 2;

  h2 {
    margin-bottom: 14px;
    font-size: 16px;
    font-weight: 700;
  }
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

  input {
    width: 100%;
    height: 38px;
    padding: 0 12px;
    border: 1px solid var(--line-2);
    border-radius: var(--radius-pill);
    background: var(--surface);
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

.form-foot {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 14px;
  flex-wrap: wrap;
  margin-top: 6px;

  .note {
    color: var(--ink-3);
    font-size: 12px;
  }

  .fbtns {
    display: flex;
    gap: 8px;
  }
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

  .aform {
    grid-column: span 1;
  }
}
</style>
