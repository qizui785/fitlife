<script setup>
import { ref, reactive, computed, onMounted } from 'vue'
import { useRouter } from 'vue-router'
import { api } from '../api'
import { getUser, clearSession } from '../session'
import { toast } from '../toast'

const router = useRouter()
const currentUser = getUser()

const GENDERS = ['未知', '男', '女']
const ACTIVITIES = ['久坐', '轻度活动', '中度活动', '高强度']
const GOALS = ['减脂', '维持', '增肌']

const form = reactive({
  nickname: '',
  birthYear: '',
  heightCm: '',
  targetWeightKg: ''
})
const genderIndex = ref(0)
const activityIndex = ref(1)
const goalIndex = ref(0)
const target = ref(null)
const saving = ref(false)

const displayName = computed(() => form.nickname || '未命名用户')
const avatarText = computed(() => (form.nickname || 'F').slice(0, 1).toUpperCase())
const subTitle = computed(() => [GENDERS[genderIndex.value], GOALS[goalIndex.value], ACTIVITIES[activityIndex.value]].join(' · '))
const baseUrl = window.location.origin

async function load() {
  try {
    const [user, t] = await Promise.all([api.me(), api.target()])
    form.nickname = user.nickname || ''
    form.birthYear = user.birthYear ? String(user.birthYear) : ''
    form.heightCm = user.heightCm ? String(Number(user.heightCm)) : ''
    form.targetWeightKg = user.targetWeightKg ? String(Number(user.targetWeightKg)) : ''
    genderIndex.value = user.gender || 0
    activityIndex.value = (user.activityLevel || 2) - 1
    goalIndex.value = (user.goalType || 1) - 1
    target.value = t
  } catch (err) {
    toast(err.message || '加载失败')
  }
}

async function saveProfile() {
  const birthYear = Number(form.birthYear)
  const heightCm = Number(form.heightCm)
  if (!birthYear || birthYear < 1900) {
    toast('请填写出生年份')
    return
  }
  if (!heightCm || heightCm < 100) {
    toast('请填写身高')
    return
  }
  saving.value = true
  try {
    await api.updateProfile({
      nickname: form.nickname,
      gender: genderIndex.value,
      birthYear,
      heightCm,
      activityLevel: activityIndex.value + 1,
      goalType: goalIndex.value + 1,
      targetWeightKg: Number(form.targetWeightKg) > 0 ? Number(form.targetWeightKg) : null
    })
    toast('已保存')
    load()
  } catch (err) {
    toast(err.message || '保存失败')
  } finally {
    saving.value = false
  }
}

async function recalcTarget() {
  try {
    target.value = await api.recalcTarget()
    toast('已重算')
  } catch (err) {
    toast(err.message || '重算失败')
  }
}

async function clearMemory() {
  if (!window.confirm('删除后端保存的多轮对话上下文，饮食记录不受影响。')) return
  try {
    await api.clearAgentMemory()
    toast('已清空')
  } catch (err) {
    toast(err.message || '清空失败')
  }
}

function logout() {
  if (!window.confirm('确定退出当前账号吗？')) return
  clearSession()
  router.replace('/login')
}

function maskPhone(phone) {
  if (!phone) return ''
  return phone.slice(0, 3) + '****' + phone.slice(-4)
}

onMounted(load)
</script>

<template>
  <div class="page">
    <!-- 个人信息 Hero -->
    <section class="profile-hero">
      <div class="ph-deco"></div>
      <div class="avatar">{{ avatarText }}</div>
      <div class="profile-main">
        <div class="nickname">{{ displayName }}</div>
        <div class="profile-sub">{{ subTitle }}</div>
        <div v-if="currentUser && currentUser.phone" class="profile-phone num">{{ maskPhone(currentUser.phone) }}</div>
      </div>
    </section>

    <!-- 档案 -->
    <section class="card">
      <div class="section-title">档案</div>

      <div class="form-row">
        <span class="form-label">昵称</span>
        <input v-model="form.nickname" class="form-input" placeholder="给自己起个名字" />
      </div>

      <div class="form-row">
        <span class="form-label">性别</span>
        <div class="gender-seg">
          <button
            v-for="(name, index) in GENDERS"
            :key="name"
            class="gender-item"
            :class="{ active: genderIndex === index }"
            @click="genderIndex = index"
          >{{ name }}</button>
        </div>
      </div>

      <div class="form-row">
        <span class="form-label">出生年份</span>
        <input v-model="form.birthYear" class="form-input num" type="number" inputmode="numeric" placeholder="2000" />
      </div>

      <div class="form-row">
        <span class="form-label">身高</span>
        <input v-model="form.heightCm" class="form-input num" type="number" inputmode="decimal" placeholder="170" />
        <span class="form-unit">cm</span>
      </div>

      <div class="form-row">
        <span class="form-label">活动量</span>
        <select v-model.number="activityIndex" class="form-select">
          <option v-for="(name, index) in ACTIVITIES" :key="name" :value="index">{{ name }}</option>
        </select>
      </div>

      <div class="form-row">
        <span class="form-label">目标</span>
        <select v-model.number="goalIndex" class="form-select">
          <option v-for="(name, index) in GOALS" :key="name" :value="index">{{ name }}</option>
        </select>
      </div>

      <div class="form-row">
        <span class="form-label">目标体重</span>
        <input v-model="form.targetWeightKg" class="form-input num" type="number" inputmode="decimal" placeholder="选填" />
        <span class="form-unit">kg</span>
      </div>

      <button class="btn btn-primary save-btn" :disabled="saving" @click="saveProfile">
        {{ saving ? '保存中…' : '保存档案并重算目标' }}
      </button>
    </section>

    <!-- 每日目标 -->
    <section class="card delay-1">
      <div class="between target-head">
        <div class="section-title no-mb">每日目标</div>
        <span v-if="target" class="small muted num">BMR {{ target.bmr }} · TDEE {{ target.tdee }}</span>
      </div>
      <div v-if="target" class="target-grid">
        <div class="target-item">
          <span class="target-num num">{{ target.kcal }}</span>
          <span class="target-label">热量 kcal</span>
        </div>
        <div class="target-item">
          <span class="target-num num">{{ target.proteinG }}</span>
          <span class="target-label">蛋白质 g</span>
        </div>
        <div class="target-item">
          <span class="target-num num">{{ target.carbsG }}</span>
          <span class="target-label">碳水 g</span>
        </div>
        <div class="target-item">
          <span class="target-num num">{{ target.fatG }}</span>
          <span class="target-label">脂肪 g</span>
        </div>
      </div>
      <button class="btn btn-plain recalc-btn" @click="recalcTarget">按当前档案重算</button>
    </section>

    <!-- 设置 -->
    <section class="card delay-2">
      <button class="action-row" @click="clearMemory">
        <span class="action-text">清空助手对话记忆</span>
        <span class="action-arrow">›</span>
      </button>
      <button class="action-row" @click="logout">
        <span class="action-text logout-text">退出登录</span>
        <span class="action-arrow">›</span>
      </button>
      <div class="action-row">
        <span class="action-text">服务地址</span>
        <span class="action-value">{{ baseUrl }}</span>
      </div>
    </section>

    <!-- 关于 -->
    <section class="card delay-3">
      <router-link to="/about" class="action-row">
        <span class="action-text">隐私政策与免责声明</span>
        <span class="action-arrow">›</span>
      </router-link>
    </section>

    <div class="footer">FitLife · 健身饮食管理</div>
    <div class="footer-tip">本工具仅用于日常饮食记录，不构成医疗或营养建议</div>
  </div>
</template>

<style scoped>
.profile-hero {
  position: relative;
  overflow: hidden;
  display: flex;
  align-items: center;
  gap: 14px;
  padding: 18px;
  border-radius: 24px;
  background: linear-gradient(140deg, #312e81 0%, #6366f1 55%, #06b6d4 100%);
  color: #fff;
  box-shadow: 0 16px 36px rgba(49, 46, 129, 0.28);
  margin-bottom: 12px;
  animation: fade-up 0.44s var(--ease) both;
}

.ph-deco {
  position: absolute;
  width: 140px;
  height: 140px;
  right: -40px;
  top: -50px;
  border-radius: 50%;
  background: radial-gradient(circle, rgba(236, 72, 153, 0.4), transparent 70%);
}

.avatar {
  position: relative;
  width: 54px;
  height: 54px;
  border-radius: 50%;
  background: rgba(255, 255, 255, 0.2);
  border: 2px solid rgba(255, 255, 255, 0.35);
  display: flex;
  align-items: center;
  justify-content: center;
  font-size: 22px;
  font-weight: 700;
  flex-shrink: 0;
}

.profile-main {
  position: relative;
  min-width: 0;
}

.nickname {
  font-size: 19px;
  font-weight: 700;
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}

.profile-sub {
  margin-top: 4px;
  font-size: 12px;
  color: rgba(255, 255, 255, 0.72);
}

.profile-phone {
  margin-top: 2px;
  font-size: 11.5px;
  color: rgba(255, 255, 255, 0.6);
}

.action-text.logout-text {
  color: var(--coral);
}

.form-row {
  display: flex;
  align-items: center;
  padding: 9px 0;
  border-bottom: 1px dashed #f0f2f7;
}

.form-label {
  width: 82px;
  flex-shrink: 0;
  font-size: 13.5px;
  color: var(--ink-2);
}

.form-input {
  flex: 1;
  min-width: 0;
  height: 36px;
  border: none;
  outline: none;
  background: transparent;
  font-size: 14px;
  color: var(--ink);
  text-align: right;
  padding-right: 6px;
}

.form-input::placeholder {
  color: var(--ink-4);
}

.form-unit {
  width: 26px;
  text-align: right;
  font-size: 12.5px;
  color: var(--ink-3);
}

.form-select {
  flex: 1;
  height: 36px;
  border: none;
  outline: none;
  background: transparent;
  font-size: 14px;
  color: var(--ink);
  text-align: right;
  text-align-last: right;
  padding-right: 2px;
  direction: rtl;
}

.gender-seg {
  flex: 1;
  display: flex;
  justify-content: flex-end;
  gap: 6px;
}

.gender-item {
  min-width: 48px;
  height: 30px;
  padding: 0 12px;
  border-radius: 15px;
  font-size: 12.5px;
  color: var(--ink-3);
  background: #f4f6fb;
  transition: background 0.2s var(--ease), color 0.2s var(--ease);
}

.gender-item.active {
  background: var(--grad-brand);
  color: #fff;
  font-weight: 600;
}

.save-btn {
  margin-top: 16px;
}

.target-head {
  margin-bottom: 12px;
}

.target-grid {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 9px;
}

.target-item {
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 3px;
  padding: 12px 6px;
  border-radius: 14px;
  background: linear-gradient(135deg, #f5f6ff, #eefbff);
}

.target-num {
  font-size: 21px;
  font-weight: 700;
  background: linear-gradient(120deg, #4f46e5, #06b6d4);
  -webkit-background-clip: text;
  background-clip: text;
  color: transparent;
}

.target-label {
  font-size: 11px;
  color: var(--ink-3);
}

.recalc-btn {
  margin-top: 12px;
  height: 42px;
  font-size: 13.5px;
}

.action-row {
  width: 100%;
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 13px 2px;
  border-bottom: 1px dashed #f0f2f7;
  text-align: left;
  transition: opacity 0.16s;
}

.action-row:last-child {
  border-bottom: none;
}

.action-row:active {
  opacity: 0.65;
}

.action-text {
  font-size: 14px;
  color: var(--ink-2);
}

.action-arrow {
  color: var(--ink-4);
  font-size: 16px;
}

.action-value {
  font-size: 12px;
  color: var(--ink-3);
  max-width: 60%;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.footer {
  text-align: center;
  font-size: 11px;
  color: var(--ink-4);
  padding: 26px 0 8px;
  letter-spacing: 0.5px;
}

.footer-tip {
  text-align: center;
  font-size: 10.5px;
  line-height: 1.6;
  color: var(--ink-4);
  padding: 0 26px 20px;
}
</style>
