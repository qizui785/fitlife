<script setup>
import { ref, computed, onMounted, onBeforeUnmount, nextTick } from 'vue'
import { useRouter } from 'vue-router'
import { api } from '../api'
import { toast } from '../toast'
import { fmt, today, dateLabelOf, parseDate, num } from '../utils'

const router = useRouter()

const MEAL_NAMES = { 1: '早餐', 2: '午餐', 3: '晚餐', 4: '加餐' }
const MEAL_COLORS = { 1: '#f59e0b', 2: '#4f6bff', 3: '#8b5cf6', 4: '#10b981' }
const WEEK_LABELS = ['日', '一', '二', '三', '四', '五', '六']

const loading = ref(true)
const currentDate = ref(today())
const dateLabel = computed(() => dateLabelOf(parseDate(currentDate.value)))
const isToday = computed(() => currentDate.value === today())
const todayStr = ref(today())

const board = ref({ targetKcal: 0, intakeKcal: 0, remainKcal: 0, logCount: 0 })
const macros = ref([])
const groups = ref([])
const weekBars = ref([])
const weekAvg = ref(0)
const weekDays = ref(0)

const displayIntake = ref(0)
const displayRemain = ref(0)
const over = computed(() => num(board.value.targetKcal) > 0 && num(board.value.intakeKcal) > num(board.value.targetKcal))

const agentInput = ref('')
const agentReply = ref('')
const unmatchedTip = ref('')
const sending = ref(false)

const ringRef = ref(null)
const pageRef = ref(null)

let ringRaf = 0
let countRaf = 0
let touchX = null

function easeOutCubic(t) {
  return 1 - Math.pow(1 - t, 3)
}

async function reload(date) {
  const target = date || currentDate.value
  try {
    const [b, logs] = await Promise.all([api.board(target), api.logs(target)])
    board.value = b || { targetKcal: 0, intakeKcal: 0, remainKcal: 0, logCount: 0 }

    const targetKcal = num(board.value.targetKcal)
    const intake = num(board.value.intakeKcal)
    const remain = num(board.value.remainKcal)

    macros.value = [
      { name: '蛋白质', intake: num(board.value.proteinIntake), target: num(board.value.proteinTarget), color: '#8b5cf6' },
      { name: '碳水', intake: num(board.value.carbsIntake), target: num(board.value.carbsTarget), color: '#f59e0b' },
      { name: '脂肪', intake: num(board.value.fatIntake), target: num(board.value.fatTarget), color: '#06b6d4' }
    ].map(item => ({
      name: item.name,
      color: item.color,
      intakeText: item.intake.toFixed(1),
      targetText: Math.round(item.target),
      percent: item.target > 0 ? Math.min(item.intake / item.target, 1) * 100 : 0
    }))

    const list = logs || []
    groups.value = [1, 2, 3, 4]
      .map(meal => {
        const items = list.filter(log => log.meal === meal)
        return {
          meal,
          name: MEAL_NAMES[meal],
          color: MEAL_COLORS[meal],
          items,
          kcal: Math.round(items.reduce((sum, log) => sum + num(log.kcal), 0))
        }
      })
      .filter(group => group.items.length > 0)

    loading.value = false
    await nextTick()
    drawRing(targetKcal > 0 ? Math.min(intake / targetKcal, 1) : 0, over.value)
    countNumbers(Math.round(intake), Math.abs(Math.round(remain)))
  } catch (err) {
    loading.value = false
    toast(err.message || '加载失败')
  }
}

/** 最近 7 天（含今天）：并发拉每日汇总画成柱状图 */
async function loadWeek() {
  const now = new Date()
  const todayValue = fmt(now)
  const days = []
  for (let i = 6; i >= 0; i--) {
    const d = new Date(now.getFullYear(), now.getMonth(), now.getDate() - i)
    days.push({ date: fmt(d), label: WEEK_LABELS[d.getDay()] })
  }
  const list = await Promise.all(days.map(day => api.board(day.date).catch(() => null)))
  const bars = days.map((day, index) => {
    const b = list[index]
    const intake = b ? num(b.intakeKcal) : 0
    const target = b ? num(b.targetKcal) : 0
    const ratio = target > 0 ? Math.min(intake / target, 1) : 0
    return {
      date: day.date,
      label: day.label,
      isToday: day.date === todayValue,
      intake: Math.round(intake),
      over: target > 0 && intake > target,
      empty: intake <= 0,
      height: intake <= 0 ? 6 : Math.max(Math.round(ratio * 100), 10)
    }
  })
  const active = bars.filter(bar => bar.intake > 0)
  weekBars.value = bars
  weekDays.value = active.length
  weekAvg.value = active.length
    ? Math.round(active.reduce((sum, bar) => sum + bar.intake, 0) / active.length)
    : 0
}

/* ---------------------------- 数值与环形动画 ---------------------------- */

function countNumbers(intake, remain) {
  cancelAnimationFrame(countRaf)
  const start = performance.now()
  const duration = 620
  const step = now => {
    const t = Math.min((now - start) / duration, 1)
    const ease = easeOutCubic(t)
    displayIntake.value = Math.round(intake * ease)
    displayRemain.value = Math.round(remain * ease)
    if (t < 1) countRaf = requestAnimationFrame(step)
  }
  countRaf = requestAnimationFrame(step)
}

/** 环形进度：紫→青渐变，超额时转橙→红 */
function drawRing(ratio, isOver) {
  const canvas = ringRef.value
  if (!canvas) return
  const ctx = canvas.getContext('2d')
  const dpr = window.devicePixelRatio || 1
  const size = canvas.clientWidth || 176
  const targetSize = Math.round(size * dpr)
  if (canvas.width !== targetSize) {
    canvas.width = targetSize
    canvas.height = targetSize
  }
  ctx.setTransform(1, 0, 0, 1, 0, 0)
  ctx.scale(dpr, dpr)

  const center = size / 2
  const radius = center - 11
  const lineWidth = 13
  const gradient = ctx.createLinearGradient(0, 0, size, size)
  if (isOver) {
    gradient.addColorStop(0, '#fbbf24')
    gradient.addColorStop(1, '#f43f5e')
  } else {
    gradient.addColorStop(0, '#a78bfa')
    gradient.addColorStop(0.55, '#60a5fa')
    gradient.addColorStop(1, '#22d3ee')
  }

  const paint = value => {
    ctx.clearRect(0, 0, size, size)
    ctx.lineCap = 'round'
    ctx.lineWidth = lineWidth

    ctx.beginPath()
    ctx.arc(center, center, radius, 0, Math.PI * 2)
    ctx.strokeStyle = 'rgba(255, 255, 255, 0.16)'
    ctx.stroke()

    if (value > 0.001) {
      const start = -Math.PI / 2
      ctx.beginPath()
      ctx.arc(center, center, radius, start, start + Math.PI * 2 * value)
      ctx.strokeStyle = gradient
      ctx.stroke()
    }
  }

  cancelAnimationFrame(ringRaf)
  const begin = performance.now()
  const duration = 760
  const step = now => {
    const t = Math.min((now - begin) / duration, 1)
    paint(ratio * easeOutCubic(t))
    if (t < 1) ringRaf = requestAnimationFrame(step)
  }
  ringRaf = requestAnimationFrame(step)
}

/* ---------------------------- 日期切换 ---------------------------- */

function selectDate(value) {
  if (!value || value === currentDate.value) return
  if (value > today()) {
    toast('不能选未来的日期')
    return
  }
  currentDate.value = value
  reload(value)
}

function onDatePick(e) {
  const value = e.target.value
  if (value > today()) {
    toast('不能选未来的日期')
    e.target.value = currentDate.value
    return
  }
  selectDate(value)
}

function shiftDate(delta) {
  const cur = parseDate(currentDate.value)
  cur.setDate(cur.getDate() + delta)
  const next = fmt(cur)
  if (next > today()) return
  currentDate.value = next
  reload(next)
}

function goDate(date) {
  selectDate(date)
}

function onTouchStart(e) {
  touchX = e.touches && e.touches.length ? e.touches[0].clientX : null
}

function onTouchEnd(e) {
  if (touchX === null) return
  const endX = e.changedTouches && e.changedTouches.length ? e.changedTouches[0].clientX : touchX
  const dx = endX - touchX
  touchX = null
  if (Math.abs(dx) < 60) return
  // 右滑看更早，左滑回今天
  shiftDate(dx > 0 ? -1 : 1)
}

/* ---------------------------- 交互 ---------------------------- */

async function sendAgent() {
  const message = (agentInput.value || '').trim()
  if (!message || sending.value) {
    if (!message) toast('说点什么吧')
    return
  }
  sending.value = true
  try {
    const vo = await api.agentChat(message)
    agentInput.value = ''
    agentReply.value = vo.reply || ''
    unmatchedTip.value = vo.unmatched && vo.unmatched.length
      ? '有 ' + vo.unmatched.length + ' 个食物没匹配上'
      : ''
    // 记录一律落到今天，当前若停在历史日期则自动跳回，否则看不到刚记的内容
    let date = currentDate.value
    if (!isToday.value) {
      date = today()
      currentDate.value = date
      toast('已记录到今天')
    }
    await reload(date)
    loadWeek()
  } catch (err) {
    toast(err.message || '助手暂时不可用')
  } finally {
    sending.value = false
  }
}

function goChat() {
  router.push('/chat')
}

onMounted(() => {
  reload()
  loadWeek()
})

onBeforeUnmount(() => {
  cancelAnimationFrame(ringRaf)
  cancelAnimationFrame(countRaf)
})
</script>

<template>
  <div ref="pageRef" class="page" @touchstart="onTouchStart" @touchend="onTouchEnd">
    <!-- 加载骨架屏 -->
    <template v-if="loading">
      <div class="hero hero-sk">
        <div class="between">
          <div class="sk sk-light" style="width: 120px; height: 17px"></div>
          <div class="sk sk-light" style="width: 56px; height: 26px; border-radius: 13px"></div>
        </div>
        <div class="hero-main">
          <div class="sk sk-light sk-ring"></div>
          <div class="hero-meta">
            <div class="sk sk-light" style="width: 70%; height: 14px"></div>
            <div class="sk sk-light" style="width: 50%; height: 14px; margin-top: 18px"></div>
          </div>
        </div>
      </div>
      <div class="card">
        <div class="sk" style="height: 18px; width: 46%; margin-bottom: 16px"></div>
        <div class="sk" style="height: 10px; width: 88%; margin-bottom: 12px"></div>
        <div class="sk" style="height: 10px; width: 72%; margin-bottom: 12px"></div>
        <div class="sk" style="height: 10px; width: 80%"></div>
      </div>
    </template>

    <template v-else>
      <!-- Hero -->
      <section class="hero">
        <div class="hero-deco deco-a float-slow"></div>
        <div class="hero-deco deco-b"></div>
        <div class="hero-deco deco-c"></div>

        <div class="hero-top between">
          <div class="date-nav">
            <button class="nav-btn" aria-label="前一天" @click="shiftDate(-1)">‹</button>
            <label class="date-box">
              <span class="date-line">
                <span class="date-main">{{ dateLabel }}</span>
                <span class="date-caret">▾</span>
              </span>
              <span class="date-sub">{{ board.logCount ? '已记录 ' + board.logCount + ' 条' : '暂无记录' }}</span>
              <input
                class="date-native"
                type="date"
                :value="currentDate"
                :max="todayStr"
                @change="onDatePick"
              />
            </label>
            <button class="nav-btn" :class="{ disabled: isToday }" aria-label="后一天" @click="shiftDate(1)">›</button>
          </div>
          <button class="hero-chip" @click="goChat">问助手</button>
        </div>

        <div class="hero-main">
          <div class="ring-box">
            <canvas ref="ringRef" class="ring-canvas"></canvas>
            <div class="ring-center">
              <span class="ring-value num">{{ displayIntake }}</span>
              <span class="ring-label">已摄入 kcal</span>
            </div>
          </div>
          <div class="hero-meta">
            <div class="hero-meta-item">
              <span class="hero-meta-num num">{{ Math.round(num(board.targetKcal)) }}</span>
              <span class="hero-meta-label">目标 kcal</span>
            </div>
            <div class="hero-meta-item">
              <span class="hero-meta-num num" :class="{ warn: over }">{{ displayRemain }}</span>
              <span class="hero-meta-label">{{ over ? '已超出 kcal' : '还可吃 kcal' }}</span>
            </div>
          </div>
        </div>

        <div class="hero-swipe-tip">左右滑动切换日期</div>
      </section>

      <!-- 三大营养素 -->
      <section class="card card-glow delay-1">
        <div class="section-title">三大营养素</div>
        <div v-for="item in macros" :key="item.name" class="macro">
          <div class="between macro-head">
            <div class="row macro-name-box">
              <span class="macro-dot" :style="{ background: item.color, boxShadow: '0 0 6px ' + item.color }"></span>
              <span class="macro-name">{{ item.name }}</span>
            </div>
            <span class="small muted num">{{ item.intakeText }} / {{ item.targetText }} g</span>
          </div>
          <div class="bar">
            <div
              class="bar-fill"
              :style="{ width: item.percent + '%', background: 'linear-gradient(90deg, ' + item.color + ', ' + item.color + 'b3)' }"
            ></div>
          </div>
        </div>
      </section>

      <!-- AI 一句话记录 -->
      <section class="card delay-2">
        <div class="row ai-head">
          <div class="ai-badge float-slow">AI</div>
          <span class="ai-title">一句话记录</span>
          <span v-if="!isToday" class="ai-hint">记到今天</span>
        </div>
        <div class="agent-row">
          <input
            v-model="agentInput"
            class="agent-input"
            placeholder="午饭吃了米饭和鸡胸肉 150g"
            @keyup.enter="sendAgent"
          />
          <button class="agent-send" :class="{ disabled: sending }" @click="sendAgent">
            {{ sending ? '识别中' : '发送' }}
          </button>
        </div>
        <div v-if="agentReply" class="agent-reply">{{ agentReply }}</div>
        <div v-if="unmatchedTip" class="unmatched-tip" @click="goChat">{{ unmatchedTip }} ›</div>
      </section>

      <!-- 当日饮食 -->
      <section v-if="groups.length" class="card delay-3">
        <div class="section-title">{{ isToday ? '今日饮食' : '当天饮食' }}</div>
        <div v-for="group in groups" :key="group.meal" class="meal">
          <div class="between meal-head">
            <div class="row meal-name-box">
              <span class="meal-bar" :style="{ background: 'linear-gradient(180deg, ' + group.color + ', ' + group.color + '80)' }"></span>
              <span class="meal-name">{{ group.name }}</span>
            </div>
            <span class="small muted num">{{ group.kcal }} kcal</span>
          </div>
          <div v-for="log in group.items" :key="log.id" class="food-line">
            <span class="food-name">{{ log.foodName }}</span>
            <span class="small muted num">{{ log.amountG }} g · {{ log.kcal }} kcal</span>
          </div>
        </div>
      </section>

      <div v-else class="empty">
        <div class="empty-mark"></div>
        <span>{{ isToday ? '今天还没有记录，试试上面的一句话输入' : '这天没有记录' }}</span>
      </div>

      <!-- 最近 7 天 -->
      <section v-if="weekBars.length" class="card delay-4">
        <div class="between week-head">
          <div class="section-title no-mb">最近 7 天</div>
          <span v-if="weekDays" class="small muted num">周均 {{ weekAvg }} kcal · {{ weekDays }} 天有记录</span>
        </div>
        <div class="week-chart">
          <button
            v-for="bar in weekBars"
            :key="bar.date"
            class="week-col"
            :aria-label="bar.date + ' ' + bar.intake + ' kcal'"
            @click="goDate(bar.date)"
          >
            <div class="week-bar-wrap">
              <div
                class="week-bar"
                :class="{ today: bar.isToday, over: bar.over, empty: bar.empty }"
                :style="{ height: bar.height + '%' }"
              ></div>
            </div>
            <span class="week-label" :class="{ on: bar.isToday }">{{ bar.label }}</span>
          </button>
        </div>
      </section>
    </template>
  </div>
</template>

<style scoped>
/* ============================== Hero ============================== */
.hero {
  position: relative;
  overflow: hidden;
  border-radius: 26px;
  padding: 16px 18px 14px;
  background: var(--grad-hero);
  color: #fff;
  box-shadow: 0 16px 36px rgba(49, 46, 129, 0.32);
  animation: fade-up 0.44s var(--ease) both;
}

.hero-deco {
  position: absolute;
  border-radius: 50%;
  pointer-events: none;
}

.deco-a {
  width: 150px;
  height: 150px;
  right: -46px;
  top: -56px;
  background: radial-gradient(circle, rgba(167, 139, 250, 0.55), transparent 70%);
}

.deco-b {
  width: 120px;
  height: 120px;
  left: -36px;
  bottom: -46px;
  background: radial-gradient(circle, rgba(34, 211, 238, 0.45), transparent 70%);
}

.deco-c {
  width: 80px;
  height: 80px;
  right: 72px;
  bottom: -26px;
  background: radial-gradient(circle, rgba(244, 114, 182, 0.35), transparent 70%);
}

.hero-top {
  position: relative;
  z-index: 1;
}

.date-nav {
  display: flex;
  align-items: center;
  gap: 4px;
}

.nav-btn {
  width: 32px;
  height: 32px;
  border-radius: 50%;
  background: rgba(255, 255, 255, 0.12);
  color: #fff;
  font-size: 20px;
  line-height: 1;
  display: flex;
  align-items: center;
  justify-content: center;
  transition: background 0.2s var(--ease), transform 0.16s var(--ease), opacity 0.2s;
  flex-shrink: 0;
}

.nav-btn:active {
  transform: scale(0.92);
  background: rgba(255, 255, 255, 0.22);
}

.nav-btn.disabled {
  opacity: 0.32;
  pointer-events: none;
}

.date-box {
  position: relative;
  display: flex;
  flex-direction: column;
  margin: 0 8px;
  min-width: 78px;
  cursor: pointer;
}

.date-line {
  display: flex;
  align-items: center;
}

.date-main {
  font-size: 17px;
  font-weight: 700;
  letter-spacing: 0.5px;
}

.date-caret {
  font-size: 9px;
  color: rgba(255, 255, 255, 0.55);
  margin-left: 3px;
}

.date-sub {
  font-size: 11px;
  color: rgba(255, 255, 255, 0.55);
  margin-top: 2px;
}

.date-native {
  position: absolute;
  inset: 0;
  width: 100%;
  height: 100%;
  opacity: 0;
  cursor: pointer;
}

.hero-chip {
  padding: 0 14px;
  height: 30px;
  border-radius: 15px;
  background: rgba(255, 255, 255, 0.16);
  border: 1px solid rgba(255, 255, 255, 0.18);
  color: #fff;
  font-size: 12px;
  font-weight: 600;
  backdrop-filter: blur(6px);
  transition: transform 0.16s var(--ease), background 0.2s;
}

.hero-chip:active {
  transform: scale(0.95);
  background: rgba(255, 255, 255, 0.26);
}

.hero-main {
  position: relative;
  z-index: 1;
  display: flex;
  align-items: center;
  gap: 20px;
  margin-top: 14px;
}

.ring-box {
  position: relative;
  width: 172px;
  height: 172px;
  flex-shrink: 0;
}

.ring-canvas {
  width: 100%;
  height: 100%;
  display: block;
}

.ring-center {
  position: absolute;
  inset: 0;
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  pointer-events: none;
}

.ring-value {
  font-size: 30px;
  font-weight: 700;
  line-height: 1.1;
  letter-spacing: -0.5px;
}

.ring-label {
  font-size: 11px;
  color: rgba(255, 255, 255, 0.7);
  margin-top: 4px;
}

.hero-meta {
  flex: 1;
  display: flex;
  flex-direction: column;
  gap: 16px;
}

.hero-meta-item {
  display: flex;
  flex-direction: column;
}

.hero-meta-num {
  font-size: 24px;
  font-weight: 700;
  line-height: 1.15;
}

.hero-meta-num.warn {
  color: #fecdd3;
}

.hero-meta-label {
  font-size: 11.5px;
  color: rgba(255, 255, 255, 0.62);
  margin-top: 3px;
}

.hero-swipe-tip {
  position: relative;
  z-index: 1;
  text-align: center;
  font-size: 10.5px;
  color: rgba(255, 255, 255, 0.42);
  margin-top: 6px;
}

/* 骨架 */
.sk-light {
  background: linear-gradient(90deg, rgba(255, 255, 255, 0.14) 25%, rgba(255, 255, 255, 0.26) 37%, rgba(255, 255, 255, 0.14) 63%);
  background-size: 400% 100%;
}

.sk-ring {
  width: 172px;
  height: 172px;
  border-radius: 50%;
  flex-shrink: 0;
}

/* ============================== 营养素 ============================== */
.card + .card {
  margin-top: 12px;
}

.macro + .macro {
  margin-top: 14px;
}

.macro-head {
  margin-bottom: 7px;
}

.macro-dot {
  width: 8px;
  height: 8px;
  border-radius: 50%;
  margin-right: 7px;
}

.macro-name {
  font-size: 13.5px;
  color: var(--ink-2);
  font-weight: 600;
}

.bar {
  height: 8px;
  border-radius: 4px;
  background: #f1f4fa;
  overflow: hidden;
}

.bar-fill {
  height: 100%;
  border-radius: 4px;
  transition: width 0.6s var(--ease);
}

/* ============================== AI 一句话 ============================== */
.ai-head {
  margin-bottom: 12px;
}

.ai-badge {
  width: 32px;
  height: 32px;
  border-radius: 11px;
  background: var(--grad-brand);
  color: #fff;
  font-size: 11px;
  font-weight: 800;
  display: flex;
  align-items: center;
  justify-content: center;
  margin-right: 9px;
  box-shadow: 0 5px 12px rgba(99, 102, 241, 0.35);
}

.ai-title {
  font-size: 14px;
  font-weight: 700;
}

.ai-hint {
  margin-left: 8px;
  font-size: 11px;
  color: #b45309;
  background: rgba(245, 158, 11, 0.14);
  padding: 2px 8px;
  border-radius: 10px;
}

.agent-row {
  display: flex;
  gap: 8px;
  align-items: center;
}

.agent-input {
  flex: 1;
  min-width: 0;
  height: 42px;
  border-radius: 21px;
  border: 1px solid var(--line);
  background: #f7f9fc;
  padding: 0 14px;
  font-size: 14px;
  outline: none;
  transition: border-color 0.2s var(--ease), background 0.2s;
}

.agent-input:focus {
  border-color: rgba(99, 102, 241, 0.5);
  background: #fff;
}

.agent-input::placeholder {
  color: var(--ink-4);
}

.agent-send {
  flex-shrink: 0;
  height: 40px;
  padding: 0 16px;
  border-radius: 20px;
  background: var(--grad-brand);
  color: #fff;
  font-size: 13.5px;
  font-weight: 600;
  box-shadow: 0 6px 14px rgba(99, 102, 241, 0.32);
  transition: transform 0.16s var(--ease), opacity 0.2s;
}

.agent-send:active {
  transform: scale(0.95);
}

.agent-send.disabled {
  opacity: 0.55;
  pointer-events: none;
}

.agent-reply {
  margin-top: 12px;
  padding: 11px 13px;
  border-radius: 14px;
  background: linear-gradient(135deg, #f3f4ff, #eefbff);
  font-size: 13px;
  line-height: 1.65;
  color: var(--ink-2);
  white-space: pre-wrap;
  animation: fade-up 0.3s var(--ease) both;
}

.unmatched-tip {
  margin-top: 10px;
  font-size: 12px;
  color: #b45309;
  cursor: pointer;
}

/* ============================== 当日饮食 ============================== */
.meal + .meal {
  margin-top: 16px;
}

.meal-head {
  margin-bottom: 8px;
}

.meal-bar {
  width: 3px;
  height: 14px;
  border-radius: 2px;
  margin-right: 7px;
}

.meal-name {
  font-size: 13.5px;
  font-weight: 600;
  color: var(--ink-2);
}

.food-line {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 7px 0 7px 10px;
  border-top: 1px dashed #f0f2f7;
}

.food-name {
  font-size: 13.5px;
  color: var(--ink);
}

/* ============================== 最近 7 天 ============================== */
.week-head {
  margin-bottom: 10px;
}

.week-head .section-title {
  margin-bottom: 0;
}

.week-chart {
  display: flex;
  align-items: flex-end;
  height: 132px;
}

.week-col {
  flex: 1;
  height: 100%;
  display: flex;
  flex-direction: column;
  align-items: center;
  transition: opacity 0.16s var(--ease);
}

.week-col:active {
  opacity: 0.66;
}

.week-bar-wrap {
  flex: 1;
  width: 100%;
  display: flex;
  align-items: flex-end;
  justify-content: center;
  padding: 0 5px;
}

.week-bar {
  width: 100%;
  max-width: 26px;
  border-radius: 7px;
  background: linear-gradient(180deg, #cdd6fe, #a5b4fc);
  transition: height 0.55s var(--ease);
}

.week-bar.today {
  background: linear-gradient(180deg, #a78bfa, #06b6d4);
  box-shadow: 0 4px 10px rgba(139, 92, 246, 0.32);
}

.week-bar.over {
  background: linear-gradient(180deg, #fda4af, #f43f5e);
  box-shadow: 0 4px 10px rgba(244, 63, 94, 0.26);
}

.week-bar.empty {
  background: #eef1f7;
  box-shadow: none;
}

.week-label {
  margin-top: 7px;
  font-size: 11px;
  color: var(--ink-3);
}

.week-label.on {
  color: #6d28d9;
  font-weight: 700;
}
</style>
