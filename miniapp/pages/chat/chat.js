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

Page({
  data: {
    messages: [],
    input: '',
    sending: false,
    typing: false,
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
    if (this._task && this._task.abort) {
      this._task.abort()
    }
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

    const replyId = nextId()
    const messages = this.data.messages.concat(
      { id: nextId(), role: 'user', text },
      {
        id: replyId,
        role: 'agent',
        text: '',
        intentLabel: '',
        source: '',
        logged: [],
        unmatched: [],
        streaming: true
      }
    )

    this.setData(
      { messages, input: '', sending: true, typing: true, showQuick: false },
      () => this.scrollToBottom()
    )

    this._task = api.agentChatStream(text, {
      onMeta: meta => {
        this.updateMsg(replyId, {
          intentLabel: INTENT_LABELS[meta.intent] || '助手',
          source: meta.source || ''
        })
      },
      onDelta: chunk => {
        if (this.data.typing) {
          this.setData({ typing: false })
        }
        this.pushText(replyId, chunk)
      },
      onDone: vo => this.finishStream(replyId, vo),
      onError: err => this.failStream(replyId, text, err)
    })
  },

  msgIndex(id) {
    return this.data.messages.findIndex(m => m.id === id)
  },

  updateMsg(id, patch) {
    const index = this.msgIndex(id)
    if (index < 0) {
      return
    }
    const data = {}
    Object.keys(patch).forEach(key => {
      data['messages[' + index + '].' + key] = patch[key]
    })
    this.setData(data)
  },

  /** 流式增量追加，滚动做节流避免每块都触发 setData 抖动 */
  pushText(id, chunk) {
    const index = this.msgIndex(id)
    if (index < 0 || !chunk) {
      return
    }
    this.setData(
      { ['messages[' + index + '].text']: (this.data.messages[index].text || '') + chunk },
      () => this.throttledScroll()
    )
  },

  throttledScroll() {
    const now = Date.now()
    if (this._lastScroll && now - this._lastScroll < 140) {
      return
    }
    this._lastScroll = now
    this.scrollToBottom()
  },

  finishStream(id, vo) {
    const index = this.msgIndex(id)
    if (index < 0) {
      this.setData({ sending: false, typing: false })
      return
    }
    const data = { sending: false, typing: false }
    data['messages[' + index + '].streaming'] = false
    data['messages[' + index + '].logged'] = (vo && vo.logged) || []
    data['messages[' + index + '].unmatched'] = (vo && vo.unmatched) || []
    if (vo && vo.intent) {
      data['messages[' + index + '].intentLabel'] = INTENT_LABELS[vo.intent] || '助手'
    }
    if (vo && vo.source) {
      data['messages[' + index + '].source'] = vo.source
    }
    // done 里带的是完整文本，覆盖一次保证和流式结果一致
    if (vo && vo.reply) {
      data['messages[' + index + '].text'] = vo.reply
    }
    this.setData(data, () => this.scrollToBottom())
  },

  /** 流式失败：有内容就保留并标记中断，完全没内容就回退普通接口 */
  failStream(id, originalText, err) {
    this.setData({ sending: false, typing: false })
    const index = this.msgIndex(id)
    const partial = index >= 0 ? (this.data.messages[index].text || '') : ''

    if (partial) {
      this.updateMsg(id, { streaming: false })
      wx.showToast({ title: '生成中断', icon: 'none' })
      return
    }

    api.agentChat(originalText)
      .then(vo => {
        this.updateMsg(id, {
          text: vo.reply || '',
          intentLabel: INTENT_LABELS[vo.intent] || '助手',
          source: vo.source,
          logged: vo.logged || [],
          unmatched: vo.unmatched || [],
          streaming: false
        })
        this.scrollToBottom()
      })
      .catch(e => {
        this.updateMsg(id, {
          text: '请求失败：' + ((e && e.message) || (err && err.message) || '请检查后端是否启动'),
          streaming: false
        })
        this.scrollToBottom()
      })
  },

  /** scroll-top 每次递增，保证连续发送时也能滚到底部 */
  scrollToBottom() {
    this._scrollSeq = (this._scrollSeq || 0) + 1
    this.setData({ scrollTop: 100000 + this._scrollSeq })
  },

  /** 未匹配食物点一下，弹窗输入克数后按当前时段就近的餐次入库 */
  pickCandidate(e) {
    const { id, name } = e.currentTarget.dataset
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
