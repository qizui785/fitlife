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
