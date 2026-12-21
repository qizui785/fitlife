/**
 * 统一的后端访问层
 * 环境切换只改下面的 ENV 一个字：
 *   local = 电脑上开发者工具调试（localhost）
 *   lan   = 手机连同一个 Wi-Fi，真机预览（电脑局域网 IP）
 *   prod  = 后端已部署到服务器，手机随时随地用
 */
const ENV = 'prod'

const CONFIGS = {
  // 本地：后端 wx.mock=true，登录用固定的 pseudo-code，数据稳定不会每次换用户
  local: {
    baseUrl: 'http://localhost:8080',
    realWxLogin: false
  },
  // 真机：IP 换成 ipconfig 里电脑的 IPv4（手机和电脑必须同一个 Wi-Fi），换网络后 IP 会变
  lan: {
    baseUrl: 'http://10.17.96.184:8080',
    realWxLogin: false
  },
  // 线上：后端 wx.mock=false + 真 AppID，登录用 wx.login 的 code
  prod: {
    baseUrl: 'http://114.215.206.14:8088',
    realWxLogin: true
  }
}

const current = CONFIGS[ENV]
const BASE_URL = current.baseUrl

const TOKEN_KEY = 'fitlife_token'
const USER_KEY = 'fitlife_user'
const DEVICE_KEY = 'fitlife_device_code'

/** 后端 wx.mock=true 时 openid = "mock_" + code，所以 code 必须长期固定，
 *  否则每次 wx.login 的新 code 都会新建一个用户，历史数据就断了。
 *  真 AppID（wx.mock=false）下反过来：必须用 wx.login 的新 code，openid 由微信保证稳定 */
function deviceCode() {
  let code = wx.getStorageSync(DEVICE_KEY)
  if (!code) {
    code = 'dev' + Math.random().toString(36).slice(2, 10)
    wx.setStorageSync(DEVICE_KEY, code)
  }
  return code
}

/** 取登录凭证：mock 环境用固定 code，真环境走 wx.login */
function loginCode() {
  if (!current.realWxLogin) {
    return Promise.resolve(deviceCode())
  }
  return new Promise((resolve, reject) => {
    wx.login({
      success: res => {
        if (res.code) {
          resolve(res.code)
        } else {
          reject(new Error('wx.login 未返回 code'))
        }
      },
      fail: err => reject(new Error(err.errMsg || 'wx.login 失败'))
    })
  })
}

function rawRequest(path, method, data, token) {
  return new Promise((resolve, reject) => {
    wx.request({
      url: BASE_URL + path,
      method: method || 'GET',
      data: data || {},
      header: token ? { Authorization: 'Bearer ' + token } : {},
      success: resolve,
      // 微信 fail 回调给的对象只有 errMsg 没有 message，转成 Error 把真实原因透出去，
      // 否则页面兜底只会显示“加载失败”，看不到到底是域名校验还是连不上
      fail: err => reject(new Error((err && err.errMsg) || '网络请求失败'))
    })
  })
}

function login() {
  return loginCode()
    .then(code => rawRequest('/api/auth/login', 'POST', { code }))
    .then(res => {
      const body = res.data || {}
      if (res.statusCode === 200 && body.code === 0 && body.data) {
        wx.setStorageSync(TOKEN_KEY, body.data.token)
        wx.setStorageSync(USER_KEY, body.data.user)
        return body.data
      }
      throw new Error(body.msg || '登录失败')
    })
}

function clearToken() {
  wx.removeStorageSync(TOKEN_KEY)
}

/** 带登录态的请求：没 token 先登录；401 时清掉 token 重登一次再重放 */
async function request(path, options) {
  const opts = options || {}
  const method = opts.method || 'GET'
  const needAuth = opts.auth !== false

  if (needAuth && !wx.getStorageSync(TOKEN_KEY)) {
    await login()
  }
  let res = await rawRequest(path, method, opts.data, needAuth ? wx.getStorageSync(TOKEN_KEY) : null)
  if (needAuth && res.statusCode === 401) {
    clearToken()
    await login()
    res = await rawRequest(path, method, opts.data, wx.getStorageSync(TOKEN_KEY))
  }

  const body = res.data || {}
  if (res.statusCode === 200 && body.code === 0) {
    return body.data
  }
  throw new Error(body.msg || '请求失败（' + res.statusCode + '）')
}

function pad(n) {
  return n < 10 ? '0' + n : '' + n
}

function today() {
  const d = new Date()
  return d.getFullYear() + '-' + pad(d.getMonth() + 1) + '-' + pad(d.getDate())
}

/**
 * 逐字节解 UTF-8，返回已解码文本和消费到的字节位置。
 * 末尾若是不完整的多字节序列（中文被切在两包里）就停住，留给下一包合并后再解。
 */
function decodeUtf8(bytes) {
  let i = 0
  let text = ''
  while (i < bytes.length) {
    const b = bytes[i]
    if (b < 0x80) {
      text += String.fromCharCode(b)
      i += 1
    } else if (b >= 0xc0 && b <= 0xdf) {
      if (i + 1 >= bytes.length) break
      text += String.fromCharCode(((b & 0x1f) << 6) | (bytes[i + 1] & 0x3f))
      i += 2
    } else if (b >= 0xe0 && b <= 0xef) {
      if (i + 2 >= bytes.length) break
      text += String.fromCharCode(((b & 0x0f) << 12) | ((bytes[i + 1] & 0x3f) << 6) | (bytes[i + 2] & 0x3f))
      i += 3
    } else if (b >= 0xf0 && b <= 0xf7) {
      if (i + 3 >= bytes.length) break
      const cp = ((b & 0x07) << 18) | ((bytes[i + 1] & 0x3f) << 12) | ((bytes[i + 2] & 0x3f) << 6) | (bytes[i + 3] & 0x3f)
      const v = cp - 0x10000
      text += String.fromCharCode(0xd800 + (v >> 10), 0xdc00 + (v & 0x3ff))
      i += 4
    } else {
      i += 1
    }
  }
  return { text, consumed: i }
}

/**
 * Agent 流式对话：wx.request 开启 enableChunked，手动解析 SSE 帧。
 * 事件协议 meta -> delta* -> done，异常时给 error。
 * handlers: { onMeta, onDelta, onDone, onError }
 */
function agentChatStream(message, handlers) {
  const h = handlers || {}
  let pending = new Uint8Array(0)
  let buffer = ''
  let finished = false

  const handleFrame = frame => {
    let event = 'message'
    let data = ''
    frame.split('\n').forEach(line => {
      if (line.indexOf('event:') === 0) {
        event = line.slice(6).trim()
      } else if (line.indexOf('data:') === 0) {
        data += line.slice(5).trim()
      }
    })
    if (!data) {
      return
    }
    let payload
    try {
      payload = JSON.parse(data)
    } catch (e) {
      return
    }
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

  const feed = chunk => {
    if (!chunk) {
      return
    }
    const incoming = new Uint8Array(chunk)
    const merged = new Uint8Array(pending.length + incoming.length)
    merged.set(pending, 0)
    merged.set(incoming, pending.length)

    const decoded = decodeUtf8(merged)
    pending = merged.slice(decoded.consumed)
    buffer = (buffer + decoded.text).replace(/\r\n/g, '\n')

    const frames = buffer.split('\n\n')
    buffer = frames.pop() || ''
    frames.forEach(handleFrame)
  }

  const header = { 'Content-Type': 'application/json' }
  const token = wx.getStorageSync(TOKEN_KEY)
  if (token) {
    header.Authorization = 'Bearer ' + token
  }

  const task = wx.request({
    url: BASE_URL + '/api/agent/chat/stream',
    method: 'POST',
    data: { message },
    header,
    enableChunked: true,
    success(res) {
      if (res.statusCode === 401) {
        clearToken()
        if (!finished) {
          h.onError && h.onError(new Error('登录已过期'))
        }
        return
      }
      if (res.statusCode !== 200 && !finished) {
        h.onError && h.onError(new Error('请求失败（' + res.statusCode + '）'))
      } else if (!finished) {
        h.onError && h.onError(new Error('连接已断开'))
      }
    },
    fail(err) {
      if (!finished) {
        h.onError && h.onError(new Error((err && err.errMsg) || '网络请求失败'))
      }
    }
  })

  if (task && typeof task.onChunkReceived === 'function') {
    task.onChunkReceived(res => feed(res.data))
  } else if (task && task.abort) {
    // 基础库太老不支持分块，直接收掉，交给调用方降级
    task.abort()
    if (h.onError) {
      h.onError(new Error('当前基础库不支持流式输出'))
    }
  }

  return task
}

module.exports = {
  BASE_URL,
  login,
  clearToken,
  today,
  me: () => request('/api/auth/me'),
  updateProfile: data => request('/api/user/profile', { method: 'PUT', data }),
  board: date => request('/api/summary/today?date=' + (date || today())),
  logs: date => request('/api/food-log?date=' + (date || today())),
  searchFood: keyword => request('/api/food/search?limit=20&keyword=' + encodeURIComponent(keyword || '')),
  addFoodLog: data => request('/api/food-log', { method: 'POST', data }),
  removeFoodLog: id => request('/api/food-log/' + id, { method: 'DELETE' }),
  target: () => request('/api/target'),
  recalcTarget: () => request('/api/target/recalculate', { method: 'POST' }),
  saveWeight: data => request('/api/body/weight', { method: 'POST', data }),
  weightTrend: days => request('/api/body/weight?days=' + (days || 30)),
  agentChat: message => request('/api/agent/chat', { method: 'POST', data: { message } }),
  agentChatStream,
  clearAgentMemory: () => request('/api/agent/memory', { method: 'DELETE' })
}
