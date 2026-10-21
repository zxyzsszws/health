<script setup lang="ts">
import { useRouter } from 'vue-router'
import ChiSticks from '@/components/ChiSticks.vue'
import { useUserStore } from '@/stores/user'
import { useHealthStore } from '@/stores/health'
import { yuan } from '@/utils/format'

const user = useUserStore()
const health = useHealthStore()
const router = useRouter()

const week = ['一', '二', '三', '四', '五', '六', '日']
</script>

<template>
  <div class="uc">
    <section class="panel level-band">
      <div class="lv-left">
        <h2 class="u-name">{{ user.name }}</h2>
        <p class="u-level">{{ user.level }}会员 · 第 {{ user.streakDays }} 天</p>
        <div class="u-chi">
          <span class="chi-label">成长值</span>
          <ChiSticks :filled="user.growthPercent" :total="20" :stick-h="22" :animate="false" color="var(--cinnabar)" />
          <span class="chi-num num-data">{{ user.growth }} / {{ user.nextLevelGrowth }}</span>
        </div>
        <p class="lv-hint">金卡还需 {{ user.nextLevelGrowth - user.growth }} 成长值：每确认收货 1 元计 1 点。</p>
      </div>
      <dl class="lv-stats">
        <div><dt>积分</dt><dd class="num-display">{{ user.points }}</dd></div>
        <div><dt>连续调理</dt><dd class="num-display">{{ user.streakDays }}</dd></div>
        <div><dt>已完成方案</dt><dd class="num-display">3</dd></div>
      </dl>
    </section>

    <div class="grid2">
      <section class="panel">
        <div class="panel-title">
          <h3>七日签到</h3>
          <span class="sub">补签不丢连续天数</span>
        </div>
        <ul class="checkin">
          <li v-for="(d, i) in user.checkinWeek" :key="i" :class="{ done: d }">
            <span class="ci-day">周{{ week[i] }}</span>
            <span class="ci-chip" aria-hidden="true" />
            <span class="ci-state">{{ d ? '已添' : '待添' }}</span>
          </li>
        </ul>
      </section>

      <section class="panel">
        <div class="panel-title">
          <h3>最近订单</h3>
          <span class="sub link" @click="router.push('/shop')">去商城</span>
        </div>
        <ul class="rule-list orders">
          <li v-for="o in user.orders" :key="o.id">
            <div class="o-main">
              <span class="o-title">{{ o.title }}</span>
              <span class="o-no num-data">{{ o.orderNo }}</span>
            </div>
            <span class="o-amt num-data">{{ yuan(o.amount) }}</span>
            <span class="tag" :class="{ jade: o.status === '已完成' }">{{ o.status }}</span>
          </li>
        </ul>
      </section>
    </div>

    <section class="panel entries">
      <div class="panel-title"><h3>档案与地址</h3></div>
      <div class="entries-row">
        <button @click="router.push('/health')">健康档案 · 4 组调理方案</button>
        <div class="addr" v-for="a in user.addresses" :key="a.id">
          <span class="addr-name">{{ a.name }} <span class="num-data">{{ a.phone }}</span></span>
          <span class="addr-detail">{{ a.detail }}</span>
          <span v-if="a.isDefault" class="tag">默认</span>
        </div>
      </div>
    </section>
  </div>
</template>

<style scoped lang="scss">
.uc {
  display: flex;
  flex-direction: column;
  gap: 20px;
}

.level-band {
  display: flex;
  justify-content: space-between;
  gap: 40px;
}

.u-name {
  font-size: $fs-28;
}

.u-level {
  margin: 4px 0 14px;
  color: $text-2;
}

.u-chi {
  display: flex;
  align-items: center;
  gap: 12px;

  .chi-label {
    font-size: 13px;
    color: $text-3;
  }

  .chi-num {
    font-size: 13px;
    color: $text-2;
  }
}

.lv-hint {
  margin: 8px 0 0;
  font-size: 12px;
  color: $text-3;
}

.lv-stats {
  display: flex;
  gap: 38px;
  margin: 0;

  div {
    text-align: right;
  }

  dt {
    font-size: 12px;
    color: $text-3;
  }

  dd {
    margin: 2px 0 0;
    font-size: $fs-28;
    color: $ink;
  }
}

.grid2 {
  display: grid;
  grid-template-columns: minmax(0, 1fr) minmax(0, 1.2fr);
  gap: 20px;
}

.checkin {
  display: grid;
  grid-template-columns: repeat(7, 1fr);
  gap: 8px;
  margin: 0;
  padding: 0;
  list-style: none;

  li {
    border: 1px solid $line;
    border-radius: $radius-card;
    padding: 10px 6px;
    text-align: center;
    background: #fff;

    &.done {
      border-color: rgba(106, 156, 127, 0.55);
      background: rgba(106, 156, 127, 0.08);
    }
  }

  .ci-day {
    display: block;
    font-size: 12px;
    color: $text-3;
  }

  .ci-chip {
    display: block;
    width: 5px;
    height: 22px;
    margin: 8px auto 6px;
    border-radius: 2px;
    background: rgba(18, 58, 60, 0.12);

    .done & {
      background: $jade;
    }
  }

  .ci-state {
    font-size: 12px;
    color: $text-3;

    .done & {
      color: $jade;
    }
  }
}

.link {
  color: $cinnabar;
  cursor: pointer;
}

.orders {
  .o-main {
    display: flex;
    flex-direction: column;
    gap: 2px;
    flex: 1;
  }

  .o-title {
    font-size: 14px;
  }

  .o-no {
    font-size: 11px;
    color: $text-3;
  }

  .o-amt {
    font-family: $serif;
    color: $cinnabar;
  }

  .tag.jade {
    color: $jade;
    background: rgba(106, 156, 127, 0.12);
  }
}

.entries-row {
  display: flex;
  gap: 20px;
  align-items: stretch;

  button {
    border: 1px solid $line-strong;
    background: #fff;
    border-radius: $radius-card;
    padding: 14px 18px;
    font-size: 14px;
    font-family: $sans;
    color: $ink;
    cursor: pointer;

    &:hover {
      border-color: $ink;
    }
  }
}

.addr {
  flex: 1;
  border: 1px solid $line;
  border-radius: $radius-card;
  padding: 14px 18px;
  display: flex;
  align-items: baseline;
  gap: 12px;

  .addr-name {
    font-weight: 600;
  }

  .addr-detail {
    color: $text-2;
    font-size: 13px;
    flex: 1;
  }
}
</style>
