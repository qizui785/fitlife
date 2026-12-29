<script setup>
import { ref, computed, onMounted, onBeforeUnmount, nextTick, watch } from 'vue'
import { api } from '../api'
import { toast } from '../toast'
import { today, num } from '../utils'

const spans = [
  { label: '7天', days: 7, hint: '近 7 天累计变化' },
  { label: '30天', days: 30, hint: '近 30 天累计变化' },
  { label: '90天', days: 90, hint: '近 90 天累计变化' },
  { label: '全部', days: 3650, hint: '全部记录累计变化' }
]

const spanIndex = ref(1)
const points = ref([])
const weight = ref('')
const bodyFat = ref('')
const saving = ref(false)
const chartRef = ref(null)

let activeIndex = -1
let resizeObserver = null

const records = computed(() => points.value.slice().reverse())

const summary = computed(() => {
  const list = points.value
  if (!list.length) return null
  const first = num(list[0].weightKg)
  const latest = num(list[list.length - 1].weightKg)
  const delta = latest - first
  return {
    latest: latest.toFixed(1),
    deltaText: (delta > 0 ? '+' : '') + delta.toFixed(1) + ' kg',
    deltaClass: delta > 0 ? 'up' : delta < 0 ? 'down' : 'flat'
  }
})

function shortDate(value) {
  return value ? value.slice(5) : ''
}

function roundRect(ctx, x, y, w, h, r) {
  ctx.beginPath()
  ctx.moveTo(x + r, y)
  ctx.lineTo(x + w - r, y)
  ctx.arc(x + w - r, y + r, r, -Math.PI / 2, 0)
  ctx.lineTo(x + w, y + h - r)
  ctx.arc(x + w - r, y + h - r, r, 0, Math.PI / 2)
  ctx.lineTo(x + r, y + h)
  ctx.arc(x + r, y + h - r, r, Math.PI / 2, Math.PI)
  ctx.lineTo(x, y + r)
  ctx.arc(x + r, y + r, r, Math.PI, Math.PI * 1.5)
  ctx.closePath()
}

async function load() {
  try {
    const list = (await api.weightTrend(spans[spanIndex.value].days)) || []
    points.value = list
    if (list.length && !weight.value) {
      weight.value = num(list[list.length - 1].weightKg).toFixed(1)
    }
    activeIndex = -1
    await nextTick()
    drawChart(-1)
  } catch (err) {
    toast(err.message || '加载失败')
  }
}

function chooseSpan(index) {
  if (index === spanIndex.value) return
  spanIndex.value = index
  load()
}

async function saveWeight() {
  const value = Number(weight.value)
  if (!value || value <= 0) {
    toast('请输入体重')
    return
  }
  saving.value = true
  try {
    const fat = Number(bodyFat.value)
    await api.saveWeight({
      weightKg: value,
      bodyFatPct: fat > 0 ? fat : null,
      recordDate: today()
    })
    toast('已保存')
    await load()
  } catch (err) {
    toast(err.message || '保存失败')
  } finally {
    saving.value = false
  }
}

/** 平滑曲线 + 渐变面积；activeIndex >= 0 时画参考线与数值气泡 */
function drawChart(selectedIndex) {
  const list = points.value
  const canvas = chartRef.value
  if (!list.length || !canvas) return
  const ctx = canvas.getContext('2d')
  const dpr = window.devicePixelRatio || 1
  const width = canvas.clientWidth
  const height = canvas.clientHeight
  if (!width || !height) return

  const targetW = Math.round(width * dpr)
  if (canvas.width !== targetW) {
    canvas.width = targetW
    canvas.height = Math.round(height * dpr)
  }
  ctx.setTransform(1, 0, 0, 1, 0, 0)
  ctx.scale(dpr, dpr)
  ctx.clearRect(0, 0, width, height)

  const padL = 42
  const padR = 16
  const padT = 24
  const padB = 32
  const plotW = width - padL - padR
  const plotH = height - padT - padB

  const values = list.map(p => num(p.weightKg))
  let min = Math.min(...values)
  let max = Math.max(...values)
  if (max - min < 1) {
    min -= 0.5
    max += 0.5
  } else {
    const pad = (max - min) * 0.16
    min -= pad
    max += pad
  }

  // 网格线与纵轴刻度
  ctx.strokeStyle = '#f0f3f8'
  ctx.lineWidth = 1
  ctx.fillStyle = '#a6abb5'
  ctx.font = '10px sans-serif'
  for (let i = 0; i < 4; i++) {
    const y = padT + (plotH * i) / 3
    ctx.beginPath()
    ctx.moveTo(padL, y)
    ctx.lineTo(padL + plotW, y)
    ctx.stroke()
    ctx.fillText((max - ((max - min) * i) / 3).toFixed(1), 4, y + 3)
  }

  const stepX = list.length > 1 ? plotW / (list.length - 1) : 0
  const coords = list.map((p, i) => ({
    x: list.length > 1 ? padL + stepX * i : padL + plotW / 2,
    y: padT + plotH * (1 - (num(p.weightKg) - min) / (max - min))
  }))

  const tracePath = () => {
    ctx.beginPath()
    ctx.moveTo(coords[0].x, coords[0].y)
    for (let i = 0; i < coords.length - 1; i++) {
      const p0 = coords[i]
      const p1 = coords[i + 1]
      const mx = (p0.x + p1.x) / 2
      ctx.bezierCurveTo(mx, p0.y, mx, p1.y, p1.x, p1.y)
    }
  }

  if (coords.length > 1) {
    const area = ctx.createLinearGradient(0, padT, 0, padT + plotH)
    area.addColorStop(0, 'rgba(99, 102, 241, 0.26)')
    area.addColorStop(1, 'rgba(99, 102, 241, 0)')
    tracePath()
    ctx.lineTo(coords[coords.length - 1].x, padT + plotH)
    ctx.lineTo(coords[0].x, padT + plotH)
    ctx.closePath()
    ctx.fillStyle = area
    ctx.fill()

    const line = ctx.createLinearGradient(padL, 0, padL + plotW, 0)
    line.addColorStop(0, '#8b5cf6')
    line.addColorStop(1, '#06b6d4')
    tracePath()
    ctx.strokeStyle = line
    ctx.lineWidth = 2.6
    ctx.lineJoin = 'round'
    ctx.lineCap = 'round'
    ctx.stroke()
  }

  for (let i = 0; i < coords.length; i++) {
    const point = coords[i]
    const active = i === selectedIndex
    ctx.beginPath()
    ctx.arc(point.x, point.y, active ? 5 : 3.2, 0, Math.PI * 2)
    ctx.fillStyle = '#fff'
    ctx.fill()
    ctx.strokeStyle = active ? '#7c3aed' : '#6366f1'
    ctx.lineWidth = active ? 2.6 : 2
    ctx.stroke()
  }

  if (selectedIndex >= 0 && coords[selectedIndex]) {
    const point = coords[selectedIndex]
    ctx.save()
    ctx.setLineDash([4, 4])
    ctx.strokeStyle = 'rgba(99, 102, 241, 0.45)'
    ctx.lineWidth = 1
    ctx.beginPath()
    ctx.moveTo(point.x, padT)
    ctx.lineTo(point.x, padT + plotH)
    ctx.stroke()
    ctx.restore()

    const text = values[selectedIndex].toFixed(1) + ' kg'
    ctx.font = 'bold 11px sans-serif'
    const tw = ctx.measureText(text).width
    let bx = point.x - tw / 2 - 9
    bx = Math.max(padL - 26, Math.min(bx, width - padR - tw - 20))
    const by = Math.max(2, point.y - 36)
    ctx.fillStyle = 'rgba(28, 34, 48, 0.9)'
    roundRect(ctx, bx, by, tw + 18, 23, 11)
    ctx.fill()
    ctx.fillStyle = '#fff'
    ctx.fillText(text, bx + 9, by + 15.6)
  }

  ctx.fillStyle = '#a6abb5'
  ctx.font = '10px sans-serif'
  ctx.fillText(shortDate(list[0].recordDate), padL, height - 10)
  const lastLabel = shortDate(list[list.length - 1].recordDate)
  const lastWidth = ctx.measureText(lastLabel).width
  ctx.fillText(lastLabel, padL + plotW - lastWidth, height - 10)
}

function onChartPointer(e) {
  const canvas = chartRef.value
  const list = points.value
  if (!canvas || !list.length) return
  const rect = canvas.getBoundingClientRect()
  const x = e.clientX - rect.left
  const padL = 42
  const padR = 16
  const plotW = rect.width - padL - padR
  const stepX = list.length > 1 ? plotW / (list.length - 1) : 0
  let nearest = 0
  let best = Infinity
  for (let i = 0; i < list.length; i++) {
    const px = list.length > 1 ? padL + stepX * i : padL + plotW / 2
    const d = Math.abs(px - x)
    if (d < best) {
      best = d
      nearest = i
    }
  }
  if (nearest !== activeIndex || activeIndex === -1) {
    activeIndex = nearest
    drawChart(activeIndex)
  }
}

function onChartLeave() {
  if (activeIndex !== -1) {
    activeIndex = -1
    drawChart(-1)
  }
}

watch(points, () => {
  nextTick(() => drawChart(activeIndex))
})

onMounted(() => {
  load()
  if (typeof ResizeObserver !== 'undefined' && chartRef.value) {
    resizeObserver = new ResizeObserver(() => drawChart(activeIndex))
    resizeObserver.observe(chartRef.value)
  }
})

onBeforeUnmount(() => {
  if (resizeObserver) resizeObserver.disconnect()
})
</script>

<template>
  <div class="page">
    <!-- 最新体重 Hero -->
    <section v-if="summary" class="trend-hero">
      <div class="th-deco"></div>
      <div class="between th-top">
        <span class="th-label">最新体重</span>
        <span class="th-count">{{ points.length }} 次记录</span>
      </div>
      <div class="th-main">
        <span class="th-value num">{{ summary.latest }}</span>
        <span class="th-unit">kg</span>
        <span class="th-delta" :class="summary.deltaClass">{{ summary.deltaText }}</span>
      </div>
      <div class="th-hint">{{ spans[spanIndex].hint }}</div>
    </section>

    <!-- 记录体重 -->
    <section class="card">
      <div class="section-title">记录体重</div>
      <div class="input-row">
        <div class="input-box">
          <span class="input-label">体重</span>
          <div class="input-wrap">
            <input v-model="weight" class="field-input num" type="number" inputmode="decimal" placeholder="65.5" />
            <span class="input-unit">kg</span>
          </div>
        </div>
        <div class="input-box">
          <span class="input-label">体脂</span>
          <div class="input-wrap">
            <input v-model="bodyFat" class="field-input num" type="number" inputmode="decimal" placeholder="选填" />
            <span class="input-unit">%</span>
          </div>
        </div>
      </div>
      <button class="btn btn-primary save-btn" :disabled="saving" @click="saveWeight">{{ saving ? '保存中…' : '保存今天' }}</button>
    </section>

    <!-- 趋势曲线 -->
    <section class="card delay-1">
      <div class="between chart-top">
        <div class="section-title no-mb">趋势曲线</div>
        <span v-if="points.length" class="small muted">{{ points.length }} 次记录 · 按住查看</span>
      </div>
      <div class="seg">
        <button
          v-for="(span, index) in spans"
          :key="span.label"
          class="seg-item"
          :class="{ active: spanIndex === index }"
          @click="chooseSpan(index)"
        >{{ span.label }}</button>
      </div>
      <canvas
        v-show="points.length"
        ref="chartRef"
        class="chart"
        @pointermove="onChartPointer"
        @pointerdown="onChartPointer"
        @pointerleave="onChartLeave"
        @pointerup="onChartLeave"
        @pointercancel="onChartLeave"
      ></canvas>
      <div v-if="!points.length" class="empty">
        <div class="empty-mark"></div>
        <span>还没有体重记录，先在上面保存一次</span>
      </div>
    </section>

    <!-- 历史记录 -->
    <section v-if="records.length" class="card delay-2">
      <div class="section-title">历史记录</div>
      <div v-for="item in records" :key="item.id" class="record-row">
        <span class="small muted num">{{ item.recordDate }}</span>
        <div class="row record-right">
          <span class="record-weight num">{{ item.weightKg }} kg</span>
          <span v-if="item.bodyFatPct" class="small muted num">体脂 {{ item.bodyFatPct }}%</span>
        </div>
      </div>
    </section>
  </div>
</template>

<style scoped>
.trend-hero {
  position: relative;
  overflow: hidden;
  border-radius: 26px;
  padding: 16px 18px 14px;
  background: linear-gradient(140deg, #312e81 0%, #6d28d9 52%, #0ea5e9 100%);
  color: #fff;
  box-shadow: 0 16px 36px rgba(49, 46, 129, 0.3);
  margin-bottom: 12px;
  animation: fade-up 0.44s var(--ease) both;
}

.th-deco {
  position: absolute;
  width: 170px;
  height: 170px;
  right: -50px;
  top: -60px;
  border-radius: 50%;
  background: radial-gradient(circle, rgba(244, 114, 182, 0.35), transparent 70%);
  pointer-events: none;
}

.th-top {
  position: relative;
}

.th-label {
  font-size: 12px;
  color: rgba(255, 255, 255, 0.72);
}

.th-count {
  font-size: 11px;
  padding: 2px 9px;
  border-radius: 10px;
  background: rgba(255, 255, 255, 0.14);
}

.th-main {
  position: relative;
  display: flex;
  align-items: baseline;
  gap: 5px;
  margin-top: 6px;
}

.th-value {
  font-size: 38px;
  font-weight: 700;
  line-height: 1.1;
  letter-spacing: -0.5px;
}

.th-unit {
  font-size: 14px;
  color: rgba(255, 255, 255, 0.7);
}

.th-delta {
  margin-left: 8px;
  font-size: 12px;
  font-weight: 600;
  padding: 3px 9px;
  border-radius: 11px;
  background: rgba(255, 255, 255, 0.16);
  align-self: center;
}

.th-delta.up {
  color: #fecdd3;
}

.th-delta.down {
  color: #a7f3d0;
}

.th-hint {
  position: relative;
  margin-top: 8px;
  font-size: 11px;
  color: rgba(255, 255, 255, 0.55);
}

.input-row {
  display: flex;
  gap: 10px;
}

.input-box {
  flex: 1;
  min-width: 0;
}

.input-label {
  display: block;
  font-size: 12px;
  color: var(--ink-3);
  margin-bottom: 6px;
}

.input-wrap {
  position: relative;
}

.input-wrap .field-input {
  padding-right: 34px;
}

.input-unit {
  position: absolute;
  right: 12px;
  top: 50%;
  transform: translateY(-50%);
  font-size: 12.5px;
  color: var(--ink-3);
  pointer-events: none;
}

.save-btn {
  margin-top: 14px;
}

.chart-top {
  margin-bottom: 0;
}

.seg {
  display: flex;
  background: #f4f6fb;
  border-radius: 14px;
  padding: 3px;
  margin: 12px 0 6px;
}

.seg-item {
  flex: 1;
  height: 32px;
  border-radius: 11px;
  font-size: 12.5px;
  color: var(--ink-3);
  transition: background 0.24s var(--ease), color 0.24s var(--ease), box-shadow 0.24s var(--ease);
}

.seg-item.active {
  background: #fff;
  color: #5b5bd6;
  font-weight: 600;
  box-shadow: 0 3px 10px rgba(23, 28, 43, 0.08);
}

.chart {
  display: block;
  width: 100%;
  height: 210px;
  touch-action: pan-y;
}

.record-row {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 10px 0;
  border-top: 1px dashed #f0f2f7;
}

.record-right {
  gap: 10px;
}

.record-weight {
  font-size: 14px;
  font-weight: 600;
  color: var(--ink);
}
</style>
