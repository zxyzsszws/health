<script setup lang="ts">
import { ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { useCamera } from '@/composables/useCamera'
import TongueFigure from '@/components/TongueFigure.vue'

const router = useRouter()
const videoRef = ref<HTMLElement | null>(null)
const { streaming, denied, unsupported, start, capture, stop } = useCamera(videoRef as { value: HTMLVideoElement | null })

const step = ref(1)
const shot = ref<string | null>(null)
const analyzing = ref(false)
const progress = ref(0)

const steps = [
  { t: '对镜', d: '正对镜头，面部与舌体都在取景框内' },
  { t: '伸舌', d: '舌体自然伸出，舌尖放松，约三秒' },
  { t: '拍摄', d: '光线取北向自然光，避免食物染色后立刻拍' },
]

async function onCapture() {
  if (!streaming.value) {
    await start()
    if (!streaming.value) {
      // 无摄像头环境：使用示意图，保证流程可走通
      shot.value = 'demo'
      step.value = 3
      return
    }
  }
  const data = capture()
  if (data) {
    shot.value = data
    step.value = 3
    ElMessage.success('舌象已采集，可重新拍摄或提交分析')
  }
}

function analyze() {
  if (!shot.value) return
  analyzing.value = true
  progress.value = 0
  const timer = window.setInterval(() => {
    progress.value += Math.random() * 18 + 6
    if (progress.value >= 100) {
      progress.value = 100
      window.clearInterval(timer)
      window.setTimeout(() => {
        analyzing.value = false
        router.push('/ai/tongue/report/r2')
      }, 400)
    }
  }, 320)
}
</script>

<template>
  <div class="capture">
    <div class="stage panel">
      <div class="frame">
        <video v-show="streaming" ref="videoRef" class="video" playsinline muted />
        <div v-if="!streaming && !shot" class="placeholder">
          <TongueFigure :size="110" :teeth-marks="false" :coating="false" />
          <p>摄像头取景区</p>
          <p class="tip" v-if="denied">浏览器拒绝了摄像头权限。检查地址栏权限设置后再试，或先用示例舌象走一遍流程。</p>
          <p class="tip" v-else-if="unsupported">当前设备没有摄像头，可使用示例舌象。</p>
        </div>
        <div v-if="shot === 'demo' && !streaming" class="placeholder">
          <TongueFigure :size="150" />
          <p class="tip">示例舌象 · 正式使用时替换为摄像头实拍</p>
        </div>
        <img v-if="shot && shot !== 'demo'" :src="shot" class="shot" alt="已拍摄的舌象" />
        <span class="corner tl" aria-hidden="true" />
        <span class="corner tr" aria-hidden="true" />
        <span class="corner bl" aria-hidden="true" />
        <span class="corner br" aria-hidden="true" />
      </div>
      <div class="stage-actions">
        <el-button v-if="!shot" type="primary" size="large" @click="onCapture">开启摄像头并拍摄</el-button>
        <template v-else>
          <el-button size="large" plain @click="shot = null; streaming && stop(); streaming = false">重拍</el-button>
          <el-button type="primary" size="large" :loading="analyzing" @click="analyze">
            {{ analyzing ? `分析中 ${Math.round(progress)}%` : '提交分析' }}
          </el-button>
        </template>
      </div>
      <el-progress
        v-if="analyzing"
        :percentage="progress"
        :stroke-width="4"
        :show-text="false"
        color="#b54236"
        class="prog"
      />
      <p v-if="analyzing" class="anal-note">正在比对舌色、舌形、苔色、津液四项，约需 5 秒。</p>
    </div>

    <aside class="panel guide">
      <div class="panel-title"><h3>三步拍好舌象</h3></div>
      <ol class="rule-list steps">
        <li v-for="(s, i) in steps" :key="s.t" :class="{ now: step === i + 1 }">
          <span class="s-name">{{ s.t }}</span>
          <p class="s-desc">{{ s.d }}</p>
        </li>
      </ol>
      <div class="caveats">
        <h4>这些情况先别拍</h4>
        <ul>
          <li>刚喝完有色饮料、吃过带色食物</li>
          <li>刮过舌苔之后</li>
          <li>灯光偏黄或逆光</li>
        </ul>
      </div>
    </aside>
  </div>
</template>

<style scoped lang="scss">
.capture {
  display: grid;
  grid-template-columns: minmax(0, 1fr) 340px;
  gap: 20px;
  align-items: start;
}

.frame {
  position: relative;
  aspect-ratio: 4 / 3;
  background: #eef1ec;
  border-radius: $radius-card;
  display: flex;
  align-items: center;
  justify-content: center;
  overflow: hidden;
}

.video,
.shot {
  width: 100%;
  height: 100%;
  object-fit: cover;
}

.placeholder {
  text-align: center;
  color: $text-3;

  p {
    margin: 6px 0 0;
  }

  .tip {
    max-width: 320px;
    margin: 6px auto 0;
    font-size: 13px;
    line-height: 1.7;
  }
}

.corner {
  position: absolute;
  width: 18px;
  height: 18px;
  border: solid rgba(18, 58, 60, 0.45);
}

.tl {
  top: 12px;
  left: 12px;
  border-width: 2px 0 0 2px;
}

.tr {
  top: 12px;
  right: 12px;
  border-width: 2px 2px 0 0;
}

.bl {
  bottom: 12px;
  left: 12px;
  border-width: 0 0 2px 2px;
}

.br {
  bottom: 12px;
  right: 12px;
  border-width: 0 2px 2px 0;
}

.stage-actions {
  margin-top: 18px;
  display: flex;
  gap: 12px;
}

.prog {
  margin-top: 14px;
}

.anal-note {
  margin: 10px 0 0;
  font-size: 13px;
  color: $text-3;
}

.steps {
  counter-reset: s;

  li {
    display: block;
    opacity: 0.55;

    &.now {
      opacity: 1;
    }
  }

  .s-name {
    font-family: $serif;
    font-size: 15px;
    font-weight: 600;
    color: $ink;
  }

  .s-desc {
    margin: 2px 0 0;
    font-size: 13px;
    color: $text-2;
  }
}

.caveats {
  margin-top: 20px;

  h4 {
    font-size: 14px;
    margin-bottom: 6px;
  }

  ul {
    margin: 0;
    padding-left: 18px;
    font-size: 13px;
    color: $text-2;
    line-height: 1.9;
  }
}
</style>
