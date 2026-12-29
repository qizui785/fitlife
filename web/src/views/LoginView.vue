<script setup>
import { ref, onUnmounted } from 'vue'
import { useRouter, useRoute } from 'vue-router'
import { sendSmsCode, loginByPhone } from '../api'
import { toast } from '../toast'

const router = useRouter()
const route = useRoute()

const phone = ref('')
const code = ref('')
const sending = ref(false)
const logging = ref(false)
const countdown = ref(0)
let timer = null

function validPhone(v) {
  return /^1[3-9]\d{9}$/.test(v)
}

function startCountdown(seconds) {
  countdown.value = seconds
  clearInterval(timer)
  timer = setInterval(() => {
    countdown.value -= 1
    if (countdown.value <= 0) {
      clearInterval(timer)
      countdown.value = 0
    }
  }, 1000)
}

async function sendCode() {
  if (sending.value || countdown.value > 0) return
  if (!validPhone(phone.value)) {
    toast('请输入正确的 11 位手机号')
    return
  }
  sending.value = true
  try {
    const res = await sendSmsCode(phone.value)
    startCountdown(60)
    if (res.mock) {
      // 未接入真实短信服务：直接回填验证码，方便个人使用
      code.value = res.devCode || ''
      toast('测试模式验证码已自动填入：' + res.devCode)
    } else {
      toast('验证码已发送，5 分钟内有效')
    }
  } catch (err) {
    toast(err.message || '发送失败')
  } finally {
    sending.value = false
  }
}

async function submit() {
  if (logging.value) return
  if (!validPhone(phone.value)) {
    toast('请输入正确的 11 位手机号')
    return
  }
  if (!/^\d{6}$/.test(code.value)) {
    toast('请输入 6 位验证码')
    return
  }
  logging.value = true
  try {
    await loginByPhone(phone.value, code.value)
    toast('登录成功')
    const redirect = typeof route.query.redirect === 'string' ? route.query.redirect : '/'
    router.replace(redirect.startsWith('/') ? redirect : '/')
  } catch (err) {
    toast(err.message || '登录失败')
  } finally {
    logging.value = false
  }
}

onUnmounted(() => clearInterval(timer))
</script>

<template>
  <div class="login-page">
    <div class="orb orb-1"></div>
    <div class="orb orb-2"></div>

    <div class="brand">
      <div class="logo">F</div>
      <h1 class="brand-title">FitLife Agent</h1>
      <p class="brand-sub">智能饮食记录与营养管理助手</p>
    </div>

    <form class="login-card" @submit.prevent="submit">
      <div class="field">
        <label class="field-label">手机号</label>
        <input
          v-model.trim="phone"
          class="field-input num"
          type="tel"
          inputmode="numeric"
          maxlength="11"
          placeholder="请输入 11 位手机号"
          autocomplete="tel"
        />
      </div>

      <div class="field">
        <label class="field-label">验证码</label>
        <div class="code-row">
          <input
            v-model.trim="code"
            class="field-input num code-input"
            type="text"
            inputmode="numeric"
            maxlength="6"
            placeholder="6 位验证码"
            autocomplete="one-time-code"
          />
          <button
            type="button"
            class="code-btn"
            :class="{ disabled: countdown > 0 || sending }"
            :disabled="countdown > 0 || sending"
            @click="sendCode"
          >
            {{ countdown > 0 ? countdown + 's 后重发' : sending ? '发送中…' : '获取验证码' }}
          </button>
        </div>
      </div>

      <button class="btn btn-primary submit-btn" type="submit" :disabled="logging">
        {{ logging ? '登录中…' : '登录 / 注册' }}
      </button>

      <p class="agreement">
        未注册的手机号验证后将自动创建账号。登录即表示你已阅读并同意
        <router-link to="/about" class="link">《隐私政策与免责声明》</router-link>
      </p>
    </form>

    <p class="login-tip">登录后可在任意设备访问你的饮食与体重记录</p>
  </div>
</template>

<style scoped>
.login-page {
  position: relative;
  height: 100%;
  overflow-y: auto;
  padding: 56px 22px 32px;
  display: flex;
  flex-direction: column;
  background: linear-gradient(180deg, #eef0ff 0%, #f5f7fb 42%);
  overflow-x: hidden;
}

.orb {
  position: absolute;
  border-radius: 50%;
  filter: blur(4px);
  pointer-events: none;
}

.orb-1 {
  width: 220px;
  height: 220px;
  top: -90px;
  right: -70px;
  background: radial-gradient(circle, rgba(139, 92, 246, 0.34), transparent 70%);
  animation: drift 7s ease-in-out infinite;
}

.orb-2 {
  width: 180px;
  height: 180px;
  top: 60px;
  left: -80px;
  background: radial-gradient(circle, rgba(6, 182, 212, 0.3), transparent 70%);
  animation: drift 9s ease-in-out infinite reverse;
}

.brand {
  position: relative;
  text-align: center;
  margin-bottom: 30px;
  animation: fade-up 0.44s var(--ease) both;
}

.logo {
  width: 68px;
  height: 68px;
  margin: 0 auto 14px;
  border-radius: 22px;
  display: flex;
  align-items: center;
  justify-content: center;
  font-size: 34px;
  font-weight: 800;
  color: #fff;
  background: var(--grad-hero);
  box-shadow: 0 14px 30px rgba(79, 70, 229, 0.35);
}

.brand-title {
  margin: 0;
  font-size: 24px;
  font-weight: 800;
  letter-spacing: -0.4px;
  background: linear-gradient(120deg, #312e81, #6366f1 45%, #06b6d4);
  -webkit-background-clip: text;
  background-clip: text;
  color: transparent;
}

.brand-sub {
  margin: 8px 0 0;
  font-size: 13px;
  color: var(--ink-3);
}

.login-card {
  position: relative;
  background: #fff;
  border-radius: 24px;
  padding: 22px 18px 20px;
  box-shadow: 0 14px 36px rgba(79, 70, 229, 0.12);
  animation: fade-up 0.48s 0.06s var(--ease) both;
}

.field + .field {
  margin-top: 16px;
}

.field-label {
  display: block;
  font-size: 12.5px;
  font-weight: 600;
  color: var(--ink-2);
  margin-bottom: 7px;
}

.code-row {
  display: flex;
  gap: 9px;
}

.code-input {
  flex: 1;
  min-width: 0;
  letter-spacing: 2px;
}

.code-btn {
  flex-shrink: 0;
  height: 46px;
  padding: 0 13px;
  border-radius: 14px;
  font-size: 12.5px;
  font-weight: 600;
  color: #5b5bd6;
  background: linear-gradient(135deg, #eef0ff, #e6f7fb);
  transition: transform 0.16s var(--ease), opacity 0.16s;
  white-space: nowrap;
}

.code-btn:active {
  transform: scale(0.96);
}

.code-btn.disabled {
  opacity: 0.55;
  pointer-events: none;
}

.submit-btn {
  margin-top: 22px;
}

.agreement {
  margin: 14px 2px 0;
  font-size: 11.5px;
  line-height: 1.7;
  color: var(--ink-3);
  text-align: center;
}

.link {
  color: #5b5bd6;
}

.login-tip {
  position: relative;
  margin-top: auto;
  padding-top: 28px;
  text-align: center;
  font-size: 11.5px;
  color: var(--ink-4);
}
</style>
