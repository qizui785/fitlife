/**
 * 网页版统一访问层
 * - 生产环境与后端同源（nginx 同时托管静态资源与 /api 反代）
 * - 本地开发由 vite proxy 把 /api 转发到 http://localhost:8080
 * - 登录：手机号 + 短信验证码，token 存在 localStorage，401 自动跳登录页
 */
import router from './router'
import { getToken, clearSession, setSession } from './session'

const BASE = import.meta.env.VITE_API_BASE || ''

function redirectToLogin() {
  const current = router.currentRoute.value
  if (current.path !== '/login') {
    const query = current.fullPath && current.fullPath !== '/' ? { redirect: current.fullPath } : {}
    router.replace({ path: '/login', query })
  }
}

async function raw(path, options = {}) {
  const { method = 'GET', body, auth = true } = options
  const headers = {}
  if (body !== undefined) headers['Content-Type'] = 'application/json'
  const token = getToken()
  if (auth && token) headers.Authorization = 'Bearer ' + token

  let res
  try {
    res = await fetch(BASE + path, {
      method,
      headers,
      body: body === undefined ? undefined : JSON.stringify(body)
    })
  } catch (e) {
    throw new Error('网络请求失败，请检查网络或服务是否可用')
  }
  let json = null
  try {
    json = await res.json()
  } catch (e) {
    // 非 JSON 响应交给调用方按状态码处理
  }
  return { status: res.status, json }
}

/** 带登录态的请求：无 token 跳登录页；401 清会话后跳登录页 */
export async function request(path, options = {}) {
  const needAuth = options.auth !== false
  if (needAuth && !getToken()) {
    redirectToLogin()
    throw new Error('请先登录')
  }
  const res = await raw(path, options)
  if (needAuth && res.status === 401) {
    clearSession()
    redirectToLogin()
    throw new Error('登录已过期，请重新登录')
  }
  if (res.status === 200 && res.json && res.json.code === 0) {
    return res.json.data
  }
  throw new Error((res.json && res.json.msg) || '请求失败（' + res.status + '）')
}

/** 发送手机验证码；未接入真实短信时 mock 模式会回传 devCode */
export function sendSmsCode(phone) {
  return request('/api/auth/sms/send', { method: 'POST', body: { phone }, auth: false })
}

/** 拍照识别食物：上传图片（multipart），返回候选食物与营养估值 */
export async function recognizeFood(file) {
  if (!getToken()) {
    redirectToLogin()
    throw new Error('请先登录')
  }
  const form = new FormData()
  form.append('file', file)
  let res
  try {
    res = await fetch(BASE + '/api/food/recognize', {
      method: 'POST',
      headers: { Authorization: 'Bearer ' + getToken() },
      body: form
    })
  } catch (e) {
    throw new Error('网络请求失败，请检查网络或服务是否可用')
  }
  if (res.status === 401) {
    clearSession()
    redirectToLogin()
    throw new Error('登录已过期，请重新登录')
  }
  let json = null
  try {
    json = await res.json()
  } catch (e) {
    // 非 JSON 响应按状态码报错
  }
  if (res.status === 200 && json && json.code === 0) {
    return json.data
  }
  throw new Error((json && json.msg) || '识别失败（' + res.status + '）')
}

/** 手机号 + 验证码登录，未注册手机号由后端自动注册 */
export async function loginByPhone(phone, code) {
  const data = await request('/api/auth/phone-login', {
    method: 'POST',
    body: { phone, code },
    auth: false
  })
  setSession(data.token, data.user)
  return data
}

/**
 * Agent 流式对话（浏览器原生 fetch 流式读取）
 * 事件协议：meta -> delta* -> done，异常时 error
 */
export function agentChatStream(message, handlers = {}) {
  const h = handlers
  const controller = new AbortController()
  let finished = false
  let aborted = false

  if (!getToken()) {
    h.onError && h.onError(new Error('请先登录'))
    redirectToLogin()
    return { abort() {} }
  }

  const invoke = (event, payload) => {
    if (event === 'meta') {
      h.onMeta && h.onMeta(payload)
    } else if (event === 'delta') {
      h.onDelta && h.onDelta(payload.text || '')
    } else if (event === 'done') {
      finished = true
      h.onDone && h.onDone(payload)
    } else if (event === 'error') {
      finished = true
      h.onError && h.onError(new Error(payload.msg || '服务异常'))
    }
  }

  const handleFrame = frame => {
    let event = 'message'
    let data = ''
    frame.split('\n').forEach(line => {
      if (line.startsWith('event:')) {
        event = line.slice(6).trim()
      } else if (line.startsWith('data:')) {
        data += line.slice(5).trim()
      }
    })
    if (!data) return
    let payload
    try {
      payload = JSON.parse(data)
    } catch (e) {
      return
    }
    invoke(event, payload)
  }

  ;(async () => {
    try {
      const res = await fetch(BASE + '/api/agent/chat/stream', {
        method: 'POST',
        headers: {
          'Content-Type': 'application/json',
          Authorization: 'Bearer ' + getToken()
        },
        body: JSON.stringify({ message }),
        signal: controller.signal
      })
      if (res.status === 401) {
        clearSession()
        redirectToLogin()
        throw new Error('登录已过期')
      }
      if (!res.ok || !res.body) {
        throw new Error('请求失败（' + res.status + '）')
      }

      const reader = res.body.getReader()
      const decoder = new TextDecoder('utf-8')
      let buffer = ''
      while (true) {
        const { value, done } = await reader.read()
        if (done) break
        // stream: true 让解码器自己处理被切断的多字节字符
        buffer = (buffer + decoder.decode(value, { stream: true })).replace(/\r\n/g, '\n')
        let idx
        while ((idx = buffer.indexOf('\n\n')) >= 0) {
          const frame = buffer.slice(0, idx)
          buffer = buffer.slice(idx + 2)
          handleFrame(frame)
        }
      }
      if (!finished) {
        throw new Error('连接已断开')
      }
    } catch (err) {
      if (aborted) return
      if (!finished) {
        h.onError && h.onError(err instanceof Error ? err : new Error('网络请求失败'))
      }
    }
  })()

  return {
    abort() {
      aborted = true
      controller.abort()
    }
  }
}

export const api = {
  me: () => request('/api/auth/me'),
  updateProfile: data => request('/api/user/profile', { method: 'PUT', body: data }),
  board: date => request('/api/summary/today?date=' + encodeURIComponent(date)),
  logs: date => request('/api/food-log?date=' + encodeURIComponent(date)),
  searchFood: keyword => request('/api/food/search?limit=20&keyword=' + encodeURIComponent(keyword || '')),
  recognizeFood,
  addFoodLog: data => request('/api/food-log', { method: 'POST', body: data }),
  removeFoodLog: id => request('/api/food-log/' + id, { method: 'DELETE' }),
  target: () => request('/api/target'),
  recalcTarget: () => request('/api/target/recalculate', { method: 'POST' }),
  saveWeight: data => request('/api/body/weight', { method: 'POST', body: data }),
  weightTrend: days => request('/api/body/weight?days=' + (days || 30)),
  agentChat: message => request('/api/agent/chat', { method: 'POST', body: { message } }),
  agentChatStream,
  clearAgentMemory: () => request('/api/agent/memory', { method: 'DELETE' })
}
