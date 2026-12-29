<script setup>
import { ref, computed, watch, onMounted, onBeforeUnmount } from 'vue'
import { api } from '../api'
import { toast } from '../toast'
import { today, num, round1 } from '../utils'

const MEALS = ['早餐', '午餐', '晚餐', '加餐']

function defaultMealIndex() {
  const hour = new Date().getHours()
  if (hour < 10) return 0
  if (hour < 15) return 1
  if (hour < 21) return 2
  return 3
}

const keyword = ref('')
const results = ref([])
const searching = ref(false)
const logs = ref([])
const totalKcal = ref(0)
const selected = ref(null)
const grams = ref('')
const mealIndex = ref(defaultMealIndex())

let debounceTimer = null

const previewKcal = computed(() => {
  const food = selected.value
  const weight = num(grams.value)
  if (!food || weight <= 0) return 0
  return round1(num(food.kcal100g) * weight / 100)
})

/* ------------------------------ 拍照识别 ------------------------------ */
const fileInput = ref(null)
const recognizing = ref(false)
const recogItems = ref([])
const recogNote = ref('')
const showRecog = ref(false)
const addingRecog = ref(false)

function itemKcal(item) {
  return round1(num(item.kcal100g) * num(item.grams) / 100)
}

const recogSelected = computed(() => recogItems.value.filter(item => item.matched && item.selected && num(item.grams) > 0))

const recogTotalKcal = computed(() => round1(recogSelected.value.reduce((sum, item) => sum + itemKcal(item), 0)))

function pickPhoto() {
  if (recognizing.value) return
  fileInput.value && fileInput.value.click()
}

/** 前端压缩：最长边 1024px，JPEG 0.85，控制上传体积与模型 token 成本 */
function compressImage(file) {
  return new Promise((resolve, reject) => {
    const url = URL.createObjectURL(file)
    const img = new Image()
    img.onload = () => {
      URL.revokeObjectURL(url)
      const maxSide = 1024
      let width = img.naturalWidth || img.width
      let height = img.naturalHeight || img.height
      const scale = Math.min(1, maxSide / Math.max(width, height))
      width = Math.max(1, Math.round(width * scale))
      height = Math.max(1, Math.round(height * scale))
      const canvas = document.createElement('canvas')
      canvas.width = width
      canvas.height = height
      const ctx = canvas.getContext('2d')
      ctx.fillStyle = '#fff'
      ctx.fillRect(0, 0, width, height)
      ctx.drawImage(img, 0, 0, width, height)
      canvas.toBlob(blob => {
        if (!blob) {
          reject(new Error('图片压缩失败'))
          return
        }
        resolve(new File([blob], 'food.jpg', { type: 'image/jpeg' }))
      }, 'image/jpeg', 0.85)
    }
    img.onerror = () => {
      URL.revokeObjectURL(url)
      reject(new Error('无法读取这张图片，请换一张试试'))
    }
    img.src = url
  })
}

function toEditableItem(item) {
  const matched = !!item.matched && !!item.foodId
  return {
    key: Math.random().toString(36).slice(2),
    recognizedName: item.recognizedName || item.foodName || '',
    matched,
    selected: matched,
    foodId: item.foodId || null,
    foodName: item.foodName || item.recognizedName || '',
    grams: Math.max(1, Math.round(num(item.grams) || 100)),
    kcal100g: num(item.kcal100g),
    protein100g: num(item.protein100g),
    carbs100g: num(item.carbs100g),
    fat100g: num(item.fat100g),
    confidence: num(item.confidence),
    candidates: item.candidates || [],
    showCandidates: false
  }
}

async function onPickPhoto(event) {
  const file = event.target.files && event.target.files[0]
  event.target.value = ''
  if (!file) return
  if (!file.type || !file.type.startsWith('image/')) {
    toast('请选择图片文件')
    return
  }
  recognizing.value = true
  try {
    const compressed = await compressImage(file)
    const data = await api.recognizeFood(compressed)
    recogItems.value = (data.items || []).map(toEditableItem)
    recogNote.value = data.note || ''
    selected.value = null
    showRecog.value = true
  } catch (err) {
    toast(err.message || '识别失败')
  } finally {
    recognizing.value = false
  }
}

function chooseCandidate(item, candidate) {
  item.matched = true
  item.selected = true
  item.foodId = candidate.id
  item.foodName = candidate.name
  item.kcal100g = num(candidate.kcal100g)
  item.protein100g = num(candidate.protein100g)
  item.carbs100g = num(candidate.carbs100g)
  item.fat100g = num(candidate.fat100g)
  item.showCandidates = false
}

function removeRecogItem(index) {
  recogItems.value.splice(index, 1)
}

function closeRecog() {
  if (addingRecog.value) return
  showRecog.value = false
}

async function confirmRecog() {
  if (addingRecog.value) return
  const items = recogSelected.value
  if (!items.length) {
    toast('请至少选择一个已匹配的食物')
    return
  }
  addingRecog.value = true
  try {
    for (const item of items) {
      await api.addFoodLog({
        foodId: item.foodId,
        amountG: Math.round(num(item.grams)),
        meal: mealIndex.value + 1,
        source: 2
      })
    }
    showRecog.value = false
    toast('已记录 ' + items.length + ' 项')
    loadLogs()
  } catch (err) {
    toast(err.message || '记录失败')
    loadLogs()
  } finally {
    addingRecog.value = false
  }
}

async function doSearch() {
  searching.value = true
  try {
    results.value = (await api.searchFood(keyword.value)) || []
  } catch (err) {
    toast(err.message || '搜索失败')
  } finally {
    searching.value = false
  }
}

watch(keyword, () => {
  clearTimeout(debounceTimer)
  debounceTimer = setTimeout(doSearch, 320)
})

async function loadLogs() {
  try {
    const list = (await api.logs(today())) || []
    logs.value = list.map(log => ({ ...log, mealName: MEALS[log.meal - 1] || '加餐' }))
    totalKcal.value = Math.round(logs.value.reduce((sum, log) => sum + num(log.kcal), 0))
  } catch (err) {
    toast(err.message || '加载失败')
  }
}

function chooseFood(food) {
  selected.value = food
  grams.value = String(food.unitGrams || 100)
}

function closeSheet() {
  selected.value = null
}

async function confirmAdd() {
  const food = selected.value
  const weight = Number(grams.value)
  if (!food) return
  if (!weight || weight <= 0) {
    toast('克数要大于 0')
    return
  }
  try {
    await api.addFoodLog({ foodId: food.id, amountG: weight, meal: mealIndex.value + 1 })
    selected.value = null
    toast('已记录')
    loadLogs()
  } catch (err) {
    toast(err.message || '记录失败')
  }
}

async function removeLog(log) {
  if (!window.confirm('删除这条「' + log.foodName + '」记录？删除后今日汇总会同步更新。')) return
  try {
    await api.removeFoodLog(log.id)
    toast('已删除')
    loadLogs()
  } catch (err) {
    toast(err.message || '删除失败')
  }
}

onMounted(() => {
  loadLogs()
  doSearch()
})

onBeforeUnmount(() => {
  clearTimeout(debounceTimer)
})
</script>

<template>
  <div class="page">
    <!-- 拍照识别入口 -->
    <input
      ref="fileInput"
      type="file"
      accept="image/*"
      class="file-input"
      @change="onPickPhoto"
    />
    <button class="photo-card" :class="{ busy: recognizing }" @click="pickPhoto">
      <span class="photo-icon">
        <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round">
          <path d="M4 8.5A2.5 2.5 0 0 1 6.5 6h1.2l1.1-1.8h6.4L16.3 6h1.2A2.5 2.5 0 0 1 20 8.5v8A2.5 2.5 0 0 1 17.5 19h-11A2.5 2.5 0 0 1 4 16.5z" />
          <circle cx="12" cy="12.3" r="3.4" />
        </svg>
      </span>
      <span class="photo-main">
        <span class="photo-title">{{ recognizing ? '正在识别图片…' : '拍照识别卡路里' }}</span>
        <span class="photo-sub">拍一张食物照片，自动识别名称与分量，确认后计入记录</span>
      </span>
      <span class="photo-pill">{{ recognizing ? '识别中' : '去拍照' }}</span>
    </button>

    <!-- 搜索栏 -->
    <div class="search-bar">
      <span class="search-icon"></span>
      <input
        v-model="keyword"
        class="search-input"
        placeholder="搜食物，比如 米饭 / 鸡胸肉 / mifan"
        @keyup.enter="doSearch"
      />
      <button class="search-btn" @click="doSearch">搜索</button>
    </div>

    <!-- 食物库 -->
    <section class="card">
      <div class="between list-head">
        <div class="section-title no-mb">食物库</div>
        <span class="small muted">{{ searching ? '搜索中…' : results.length + ' 个结果' }}</span>
      </div>
      <button
        v-for="food in results"
        :key="food.id"
        class="food-row"
        @click="chooseFood(food)"
      >
        <div class="food-main">
          <span class="food-name">{{ food.name }}</span>
          <span class="small muted num">{{ food.kcal100g }} kcal/100g · {{ food.unitName || '份' }} {{ food.unitGrams || 100 }}g</span>
        </div>
        <span class="add-pill">添加</span>
      </button>
      <div v-if="!searching && !results.length" class="empty">
        <div class="empty-mark"></div>
        <span>没有搜到，换个关键词试试</span>
      </div>
    </section>

    <!-- 今日记录 -->
    <section class="card delay-1">
      <div class="between list-head">
        <div class="section-title no-mb">今天的记录</div>
        <span class="small muted num">{{ totalKcal }} kcal</span>
      </div>
      <div v-for="log in logs" :key="log.id" class="log-row">
        <div class="log-main">
          <div class="row">
            <span class="meal-tag">{{ log.mealName }}</span>
            <span class="food-name">{{ log.foodName }}</span>
          </div>
          <span class="small muted num">{{ log.amountG }} g · {{ log.kcal }} kcal</span>
        </div>
        <button class="del" @click="removeLog(log)">删除</button>
      </div>
      <div v-if="!logs.length" class="empty">
        <div class="empty-mark"></div>
        <span>今天还没有记录</span>
      </div>
    </section>

    <!-- 添加弹层 -->
    <transition name="fade">
      <div v-if="selected" class="mask" @click="closeSheet"></div>
    </transition>
    <transition name="slide-up">
      <div v-if="selected" class="sheet">
        <div class="sheet-handle"></div>
        <div class="sheet-title">{{ selected.name }}</div>
        <div class="sheet-sub num">
          {{ selected.kcal100g }} kcal/100g · 蛋白质 {{ selected.protein100g }}g · 碳水 {{ selected.carbs100g }}g · 脂肪 {{ selected.fat100g }}g
        </div>

        <div class="field">
          <span class="field-label">克数</span>
          <div class="field-box">
            <input v-model="grams" class="field-input num" type="number" inputmode="decimal" placeholder="100" />
            <span class="field-unit">g</span>
          </div>
        </div>

        <div class="field-label meal-label">餐次</div>
        <div class="meal-seg">
          <button
            v-for="(name, index) in MEALS"
            :key="name"
            class="meal-seg-item"
            :class="{ active: mealIndex === index }"
            @click="mealIndex = index"
          >{{ name }}</button>
        </div>

        <div class="preview">
          <span class="preview-label">本条约</span>
          <span class="preview-num num">{{ previewKcal }}</span>
          <span class="preview-unit">kcal</span>
        </div>

        <button class="btn btn-primary" @click="confirmAdd">加入记录</button>
      </div>
    </transition>

    <!-- 拍照识别结果确认弹层 -->
    <transition name="fade">
      <div v-if="showRecog" class="mask" @click="closeRecog"></div>
    </transition>
    <transition name="slide-up">
      <div v-if="showRecog" class="sheet recog-sheet">
        <div class="sheet-handle"></div>
        <div class="between">
          <div class="sheet-title">识别结果</div>
          <span class="small muted">可改克数 / 删错误项</span>
        </div>
        <div class="sheet-sub">{{ recogNote }}</div>

        <div v-if="recogItems.length" class="recog-list">
          <div v-for="(item, index) in recogItems" :key="item.key" class="recog-row" :class="{ off: item.matched && !item.selected }">
            <button
              v-if="item.matched"
              class="check"
              :class="{ on: item.selected }"
              @click="item.selected = !item.selected"
            ></button>
            <span v-else class="check warn"></span>

            <div class="recog-main">
              <div class="recog-name-line">
                <span class="recog-name">{{ item.foodName }}</span>
                <span v-if="!item.matched" class="tag tag-amber">未匹配</span>
                <span v-else-if="item.recognizedName !== item.foodName" class="small muted">识别为「{{ item.recognizedName }}」</span>
              </div>
              <div v-if="item.matched" class="recog-sub num">
                {{ item.kcal100g }} kcal/100g · 本项 {{ itemKcal(item) }} kcal
              </div>
              <div v-if="!item.matched" class="recog-unmatched">
                <button
                  class="candidate-pill"
                  @click="item.showCandidates = !item.showCandidates"
                >{{ item.showCandidates ? '收起候选' : '手动选一个匹配' }}</button>
                <div v-if="item.showCandidates" class="candidate-list">
                  <button
                    v-for="candidate in item.candidates"
                    :key="candidate.id"
                    class="candidate"
                    @click="chooseCandidate(item, candidate)"
                  >{{ candidate.name }}</button>
                  <span v-if="!item.candidates.length" class="small muted">没有候选，请在下方搜索添加</span>
                </div>
              </div>
            </div>

            <div v-if="item.matched" class="recog-grams">
              <input v-model="item.grams" class="grams-input num" type="number" inputmode="decimal" min="1" />
              <span class="small muted">g</span>
            </div>
            <button class="recog-del" @click="removeRecogItem(index)">×</button>
          </div>
        </div>
        <div v-else class="empty">
          <div class="empty-mark"></div>
          <span>没有识别到食物，试试在下方搜索添加</span>
        </div>

        <div v-if="recogItems.length" class="field-label meal-label">记到哪一餐</div>
        <div v-if="recogItems.length" class="meal-seg">
          <button
            v-for="(name, index) in MEALS"
            :key="name"
            class="meal-seg-item"
            :class="{ active: mealIndex === index }"
            @click="mealIndex = index"
          >{{ name }}</button>
        </div>

        <div v-if="recogItems.length" class="between recog-total">
          <span class="preview-label">已选 {{ recogSelected.length }} 项</span>
          <span>
            <span class="preview-num num">{{ recogTotalKcal }}</span>
            <span class="preview-unit"> kcal</span>
          </span>
        </div>

        <button
          v-if="recogItems.length"
          class="btn btn-primary"
          :disabled="addingRecog || !recogSelected.length"
          @click="confirmRecog"
        >{{ addingRecog ? '记录中…' : '确认记录 ' + recogSelected.length + ' 项' }}</button>
      </div>
    </transition>
  </div>
</template>

<style scoped>
.search-bar {
  display: flex;
  align-items: center;
  gap: 8px;
  background: #fff;
  border-radius: 22px;
  padding: 6px 7px 6px 14px;
  box-shadow: var(--shadow);
  margin-bottom: 12px;
  animation: fade-up 0.4s var(--ease) both;
}

.search-icon {
  width: 15px;
  height: 15px;
  border: 2px solid var(--ink-3);
  border-radius: 50%;
  position: relative;
  flex-shrink: 0;
}

.search-icon::after {
  content: "";
  position: absolute;
  right: -5px;
  bottom: -4px;
  width: 7px;
  height: 2px;
  border-radius: 1px;
  background: var(--ink-3);
  transform: rotate(45deg);
}

.search-input {
  flex: 1;
  min-width: 0;
  height: 34px;
  border: none;
  outline: none;
  background: transparent;
  font-size: 14px;
}

.search-input::placeholder {
  color: var(--ink-4);
}

.search-btn {
  height: 34px;
  padding: 0 15px;
  border-radius: 17px;
  background: var(--grad-brand);
  color: #fff;
  font-size: 13px;
  font-weight: 600;
  transition: transform 0.16s var(--ease);
}

.search-btn:active {
  transform: scale(0.95);
}

.list-head {
  margin-bottom: 12px;
}

.food-row {
  width: 100%;
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 10px;
  padding: 11px 4px;
  border-top: 1px dashed #f0f2f7;
  text-align: left;
  transition: background 0.16s;
  border-radius: 10px;
}

.food-row:active {
  background: #f7f9fc;
}

.food-main {
  display: flex;
  flex-direction: column;
  min-width: 0;
  gap: 3px;
}

.food-name {
  font-size: 14px;
  color: var(--ink);
  font-weight: 500;
}

.add-pill {
  flex-shrink: 0;
  padding: 4px 11px;
  border-radius: 12px;
  background: #eef0ff;
  color: #5b5bd6;
  font-size: 12px;
  font-weight: 600;
}

.log-row {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 11px 0;
  border-top: 1px dashed #f0f2f7;
}

.log-main {
  display: flex;
  flex-direction: column;
  gap: 4px;
  min-width: 0;
}

.meal-tag {
  font-size: 11px;
  padding: 2px 7px;
  border-radius: 8px;
  background: #f1f4fa;
  color: var(--ink-3);
  margin-right: 7px;
  flex-shrink: 0;
}

.del {
  font-size: 12.5px;
  color: #e0526b;
  padding: 6px 10px;
  border-radius: 10px;
  transition: background 0.16s;
}

.del:active {
  background: rgba(244, 63, 94, 0.1);
}

/* ------------------------------ 弹层 ------------------------------ */
.mask {
  position: absolute;
  inset: 0;
  background: rgba(17, 22, 38, 0.46);
  backdrop-filter: blur(2px);
  z-index: 30;
}

.sheet {
  position: absolute;
  left: 0;
  right: 0;
  bottom: 0;
  z-index: 31;
  background: #fff;
  border-radius: 26px 26px 0 0;
  padding: 10px 18px calc(22px + env(safe-area-inset-bottom, 0px));
  box-shadow: 0 -12px 40px rgba(23, 28, 43, 0.18);
}

.sheet-handle {
  width: 38px;
  height: 4px;
  border-radius: 2px;
  background: #e3e7f0;
  margin: 0 auto 14px;
}

.sheet-title {
  font-size: 19px;
  font-weight: 700;
  color: var(--ink);
}

.sheet-sub {
  font-size: 12px;
  color: var(--ink-3);
  margin-top: 5px;
  line-height: 1.5;
}

.field {
  display: flex;
  align-items: center;
  gap: 12px;
  margin-top: 16px;
}

.field-label {
  font-size: 13.5px;
  color: var(--ink-2);
  width: 40px;
  flex-shrink: 0;
}

.meal-label {
  margin-top: 16px;
  width: auto;
}

.field-box {
  flex: 1;
  position: relative;
}

.field-box .field-input {
  padding-right: 36px;
}

.field-unit {
  position: absolute;
  right: 14px;
  top: 50%;
  transform: translateY(-50%);
  font-size: 13px;
  color: var(--ink-3);
}

.meal-seg {
  display: flex;
  gap: 6px;
  background: #f4f6fb;
  border-radius: 16px;
  padding: 4px;
  margin-top: 8px;
}

.meal-seg-item {
  flex: 1;
  height: 36px;
  border-radius: 12px;
  font-size: 13px;
  color: var(--ink-3);
  transition: background 0.22s var(--ease), color 0.22s var(--ease), box-shadow 0.22s var(--ease);
}

.meal-seg-item.active {
  background: #fff;
  color: #5b5bd6;
  font-weight: 600;
  box-shadow: 0 3px 9px rgba(23, 28, 43, 0.08);
}

.preview {
  display: flex;
  align-items: baseline;
  gap: 5px;
  margin: 16px 0 14px;
  padding: 12px 14px;
  border-radius: 14px;
  background: linear-gradient(135deg, #f3f4ff, #eefbff);
}

.preview-label {
  font-size: 12.5px;
  color: var(--ink-3);
}

.preview-num {
  font-size: 24px;
  font-weight: 700;
  color: #4f46e5;
  margin-left: 2px;
}

.preview-unit {
  font-size: 12px;
  color: var(--ink-3);
}

/* ------------------------------ 拍照识别 ------------------------------ */
.file-input {
  display: none;
}

.photo-card {
  width: 100%;
  display: flex;
  align-items: center;
  gap: 11px;
  padding: 13px 14px;
  margin-bottom: 12px;
  border-radius: 20px;
  text-align: left;
  color: #fff;
  background: linear-gradient(135deg, #312e81 0%, #6366f1 55%, #06b6d4 100%);
  box-shadow: 0 10px 24px rgba(79, 70, 229, 0.26);
  transition: transform 0.18s var(--ease), opacity 0.18s var(--ease);
  animation: fade-up 0.4s var(--ease) both;
}

.photo-card:active {
  transform: scale(0.98);
}

.photo-card.busy {
  opacity: 0.78;
  pointer-events: none;
}

.photo-icon {
  width: 38px;
  height: 38px;
  border-radius: 13px;
  background: rgba(255, 255, 255, 0.18);
  border: 1px solid rgba(255, 255, 255, 0.22);
  display: flex;
  align-items: center;
  justify-content: center;
  flex-shrink: 0;
}

.photo-icon svg {
  width: 22px;
  height: 22px;
}

.photo-main {
  flex: 1;
  min-width: 0;
  display: flex;
  flex-direction: column;
  gap: 3px;
}

.photo-title {
  font-size: 14.5px;
  font-weight: 700;
}

.photo-sub {
  font-size: 11px;
  line-height: 1.45;
  color: rgba(255, 255, 255, 0.74);
}

.photo-pill {
  flex-shrink: 0;
  padding: 5px 10px;
  border-radius: 12px;
  background: rgba(255, 255, 255, 0.92);
  color: #4f46e5;
  font-size: 11.5px;
  font-weight: 700;
}

.recog-sheet {
  max-height: 88%;
  overflow-y: auto;
}

.recog-list {
  margin-top: 12px;
}

.recog-row {
  display: flex;
  align-items: flex-start;
  gap: 9px;
  padding: 10px 0;
  border-top: 1px dashed #f0f2f7;
}

.recog-row.off {
  opacity: 0.5;
}

.check {
  width: 20px;
  height: 20px;
  border-radius: 50%;
  border: 1.5px solid #d5dae6;
  flex-shrink: 0;
  margin-top: 2px;
  position: relative;
}

.check.on {
  border-color: transparent;
  background: var(--grad-brand);
}

.check.on::after {
  content: "";
  position: absolute;
  left: 6px;
  top: 3px;
  width: 5px;
  height: 9px;
  border-right: 2px solid #fff;
  border-bottom: 2px solid #fff;
  transform: rotate(40deg);
}

.check.warn {
  border-style: dashed;
  border-color: #f0b24a;
}

.recog-main {
  flex: 1;
  min-width: 0;
}

.recog-name-line {
  display: flex;
  align-items: center;
  gap: 6px;
  flex-wrap: wrap;
}

.recog-name {
  font-size: 14px;
  font-weight: 600;
  color: var(--ink);
}

.recog-sub {
  font-size: 11.5px;
  color: var(--ink-3);
  margin-top: 3px;
}

.recog-unmatched {
  margin-top: 6px;
}

.candidate-pill {
  padding: 4px 10px;
  border-radius: 11px;
  background: #f1f4fa;
  color: #5b5bd6;
  font-size: 11.5px;
  font-weight: 600;
}

.candidate-list {
  display: flex;
  flex-wrap: wrap;
  gap: 6px;
  margin-top: 7px;
}

.candidate {
  padding: 4px 10px;
  border-radius: 10px;
  background: #eef0ff;
  color: #4f46e5;
  font-size: 12px;
}

.recog-grams {
  display: flex;
  align-items: center;
  gap: 3px;
  flex-shrink: 0;
  margin-top: 1px;
}

.grams-input {
  width: 50px;
  height: 30px;
  border: 1px solid var(--line);
  border-radius: 9px;
  background: #f8fafd;
  text-align: center;
  font-size: 13px;
  color: var(--ink);
  outline: none;
  padding: 0 2px;
}

.recog-del {
  width: 22px;
  height: 22px;
  border-radius: 50%;
  color: var(--ink-4);
  font-size: 16px;
  line-height: 1;
  flex-shrink: 0;
}

.recog-total {
  margin: 14px 0 12px;
  padding: 10px 14px;
  border-radius: 14px;
  background: linear-gradient(135deg, #f3f4ff, #eefbff);
}

/* 过渡 */
.fade-enter-active,
.fade-leave-active {
  transition: opacity 0.22s var(--ease);
}

.fade-enter-from,
.fade-leave-to {
  opacity: 0;
}

.slide-up-enter-active,
.slide-up-leave-active {
  transition: transform 0.28s var(--ease);
}

.slide-up-enter-from,
.slide-up-leave-to {
  transform: translateY(100%);
}
</style>
