const api = require('../../utils/api')

const INTENT_LABELS = {
  LOG_FOOD: '记录饮食',
  QUERY_STATUS: '今日状态',
  QUERY_TREND: '趋势',
  RECOMMEND: '推荐',
  UNKNOWN: '闲聊'
}

const WELCOME = '我是你的饮食助手，一句话就能记录，比如「午饭吃了米饭和鸡胸肉 150g」。也可以问「今天还能吃多少」「推荐一份高蛋白晚餐」。'

let seq = 0

function nextId() {
  seq += 1
  return 'm' + seq
}

function guessMeal() {
  const hour = new Date().getHours()
  if (hour < 10) return 1
  if (hour < 15) return 2
  if (hour < 21) return 3
  return 4
}

function buzz(type) {
  if (wx.vibrateShort) {
    wx.vibrateShort({ type: type || 'light' })
  }
}

Page({
  data: {
    messages: [],
    input: '',
    sending: false,
    scrollTop: 0,
    showQuick: true,
    quickPrompts: [
      '午饭吃了米饭和鸡胸肉 150g',
      '今天还能吃多少',
      '推荐一份高蛋白晚餐'
    ]
  },

  onLoad() {
    this.setData({ messages: [{ id: nextId(), role: 'agent', text: WELCOME }] })
  },

  onUnload() {
    this.clearTyping()
  },

  onInput(e) {
    this.setData({ input: e.detail.value })
  },

  useQuick(e) {
    this.setData({ input: e.currentTarget.dataset.text })
    this.send()
  },

  send() {
    const text = (this.data.input || '').trim()
    if (!text || this.data.sending) {
      return
    }

    buzz('light')
    const messages = this.data.messages.concat({ id: nextId(), role: 'user', text })
    this.setData({ messages, input: '', sending: true }, () => this.scrollToBottom())

    api.agentChat(text)
      .then(vo => {
        buzz('medium')
        const id = nextId()
        const reply = {
          id,
          role: 'agent',
          text: '',
          intentLabel: INTENT_LABELS[vo.intent] || '助手',
          source: vo.source,
          logged: vo.logged || [],
          unmatched: vo.unmatched || []
        }
        this.setData(
          { messages: this.data.messages.concat(reply), sending: false, showQuick: false },
          () => this.typeText(id, vo.reply || '')
        )
      })
      .catch(err => {
        const tip = {
          id: nextId(),
          role: 'agent',
          text: '请求失败：' + (err.message || '请检查后端是否启动')
        }
        this.setData({ messages: this.data.messages.concat(tip), sending: false }, () => this.scrollToBottom())
      })
  },

  /** 回复逐字输出，结尾再滚到底，避免打字过程滚动抖动 */
  typeText(id, full) {
    this.clearTyping()
    if (!full) {
      this.scrollToBottom()
      return
    }
    let cursor = 0
    const step = Math.max(1, Math.ceil(full.length / 26))
    this._typeTimer = setInterval(() => {
      cursor = Math.min(cursor + step, full.length)
      const index = this.data.messages.findIndex(m => m.id === id)
      if (index < 0) {
        this.clearTyping()
        return
      }
      this.setData({ ['messages[' + index + '].text']: full.slice(0, cursor) })
      if (cursor >= full.length) {
        this.clearTyping()
        this.scrollToBottom()
      }
    }, 30)
  },

  clearTyping() {
    if (this._typeTimer) {
      clearInterval(this._typeTimer)
      this._typeTimer = null
    }
  },

  /** scroll-top 每次递增，保证连续发送时也能滚到底部 */
  scrollToBottom() {
    this._scrollSeq = (this._scrollSeq || 0) + 1
    this.setData({ scrollTop: 100000 + this._scrollSeq })
  },

  /** 未匹配食物点一下，弹窗输入克数后按当前时段就近的餐次入库 */
  pickCandidate(e) {
    const { id, name } = e.currentTarget.dataset
    buzz('light')
    wx.showModal({
      title: '添加 ' + name,
      editable: true,
      placeholderText: '克数，默认 100',
      success: res => {
        if (!res.confirm) {
          return
        }
        const grams = Number(res.content) > 0 ? Number(res.content) : 100
        api.addFoodLog({ foodId: Number(id), amountG: grams, meal: guessMeal() })
          .then(() => wx.showToast({ title: '已记录' }))
          .catch(err => wx.showToast({ title: err.message || '记录失败', icon: 'none' }))
      }
    })
  },

  resetMemory() {
    wx.showModal({
      title: '清空记忆',
      content: '会删除后端保存的多轮对话上下文，饮食记录不受影响。',
      success: res => {
        if (!res.confirm) {
          return
        }
        api.clearAgentMemory()
          .then(() => {
            this.setData({
              messages: [{ id: nextId(), role: 'agent', text: '记忆已清空，重新开始吧。' }],
              showQuick: true
            })
          })
          .catch(err => wx.showToast({ title: err.message || '清空失败', icon: 'none' }))
      }
    })
  }
})
