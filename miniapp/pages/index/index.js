const api = require('../../utils/api')

const MEAL_NAMES = { 1: '早餐', 2: '午餐', 3: '晚餐', 4: '加餐' }
const MEAL_COLORS = { 1: '#f5a623', 2: '#4d8dff', 3: '#8b7cf6', 4: '#22c3a6' }

function num(value) {
  const n = Number(value)
  return isNaN(n) ? 0 : n
}

Page({
  data: {
    loading: true,
    dateLabel: '',
    board: { targetKcal: 0, intakeKcal: 0, remainKcal: 0, logCount: 0 },
    intakeText: '0',
    targetText: '0',
    remainText: '0',
    over: false,
    macros: [],
    groups: [],
    agentInput: '',
    agentReply: '',
    unmatchedTip: '',
    sending: false
  },

  onShow() {
    this.reload()
  },

  onPullDownRefresh() {
    this.reload().then(() => wx.stopPullDownRefresh())
  },

  reload() {
    const date = api.today()
    const now = new Date()
    this.setData({ dateLabel: now.getMonth() + 1 + '月' + now.getDate() + '日' })

    return Promise.all([api.board(date), api.logs(date)])
      .then(([board, logs]) => {
        const target = num(board.targetKcal)
        const intake = num(board.intakeKcal)
        const over = target > 0 && intake > target
        const remain = num(board.remainKcal)

        const macros = [
          { name: '蛋白质', intake: num(board.proteinIntake), target: num(board.proteinTarget), color: '#4d8dff' },
          { name: '碳水', intake: num(board.carbsIntake), target: num(board.carbsTarget), color: '#f5a623' },
          { name: '脂肪', intake: num(board.fatIntake), target: num(board.fatTarget), color: '#22c3a6' }
        ].map(item => ({
          name: item.name,
          color: item.color,
          intakeText: item.intake.toFixed(1),
          targetText: Math.round(item.target),
          percent: item.target > 0 ? Math.min(item.intake / item.target, 1) * 100 : 0
        }))

        const groups = [1, 2, 3, 4]
          .map(meal => {
            const items = logs.filter(log => log.meal === meal)
            return {
              meal,
              name: MEAL_NAMES[meal],
              color: MEAL_COLORS[meal],
              items,
              kcal: items.reduce((sum, log) => sum + num(log.kcal), 0).toFixed(0)
            }
          })
          .filter(group => group.items.length > 0)

        this.setData(
          {
            loading: false,
            board,
            macros,
            groups,
            over,
            intakeText: '0',
            targetText: String(target),
            remainText: '0'
          },
          () => {
            this.drawRing(target > 0 ? Math.min(intake / target, 1) : 0, over)
            this.countNumbers(Math.round(intake), Math.abs(Math.round(remain)))
          }
        )
      })
      .catch(err => {
        this.setData({ loading: false })
        wx.showToast({ title: err.message || '加载失败', icon: 'none' })
      })
  },

  /** 数字滚动：从 0 缓动到目标值，避免数值直接跳变 */
  countNumbers(intake, remain) {
    if (this._countTimer) {
      clearInterval(this._countTimer)
      this._countTimer = null
    }
    let frame = 0
    const frames = 22
    this._countTimer = setInterval(() => {
      frame += 1
      const ease = 1 - Math.pow(1 - Math.min(frame / frames, 1), 3)
      this.setData({
        intakeText: String(Math.round(intake * ease)),
        remainText: String(Math.round(remain * ease))
      })
      if (frame >= frames) {
        clearInterval(this._countTimer)
        this._countTimer = null
      }
    }, 26)
  },

  onHide() {
    if (this._countTimer) {
      clearInterval(this._countTimer)
      this._countTimer = null
    }
  },

  /** 环形进度用 canvas 2d 画，底部轨道 + 缓动填充 */
  drawRing(ratio, over) {
    wx.createSelectorQuery()
      .select('#kcalRing')
      .fields({ node: true, size: true })
      .exec(res => {
        if (!res || !res[0] || !res[0].node) {
          return
        }
        const canvas = res[0].node
        const ctx = canvas.getContext('2d')
        const info = wx.getWindowInfo ? wx.getWindowInfo() : wx.getSystemInfoSync()
        const dpr = info.pixelRatio || 2
        const size = res[0].width

        canvas.width = size * dpr
        canvas.height = size * dpr
        ctx.setTransform(1, 0, 0, 1, 0, 0)
        ctx.scale(dpr, dpr)

        const center = size / 2
        const radius = center - 11
        const lineWidth = 13

        let gradient = null
        if (over) {
          gradient = ctx.createLinearGradient(0, 0, size, size)
          gradient.addColorStop(0, '#ffd166')
          gradient.addColorStop(1, '#f2603c')
        } else {
          gradient = ctx.createLinearGradient(0, 0, size, size)
          gradient.addColorStop(0, '#8fe3ff')
          gradient.addColorStop(1, '#ffffff')
        }

        const paint = value => {
          ctx.clearRect(0, 0, size, size)
          ctx.lineCap = 'round'
          ctx.lineWidth = lineWidth

          ctx.beginPath()
          ctx.arc(center, center, radius, 0, Math.PI * 2)
          ctx.strokeStyle = 'rgba(255, 255, 255, 0.18)'
          ctx.stroke()

          if (value > 0.001) {
            const start = -Math.PI / 2
            ctx.beginPath()
            ctx.arc(center, center, radius, start, start + Math.PI * 2 * value)
            ctx.strokeStyle = gradient
            ctx.stroke()
          }
        }

        const duration = 720
        let begin = 0
        const step = ts => {
          if (!begin) {
            begin = ts
          }
          const t = Math.min((ts - begin) / duration, 1)
          const ease = 1 - Math.pow(1 - t, 3)
          paint(ratio * ease)
          if (t < 1) {
            canvas.requestAnimationFrame(step)
          }
        }
        canvas.requestAnimationFrame(step)
      })
  },

  onAgentInput(e) {
    this.setData({ agentInput: e.detail.value })
  },

  sendAgent() {
    const message = (this.data.agentInput || '').trim()
    if (!message || this.data.sending) {
      if (!message) {
        wx.showToast({ title: '说点什么吧', icon: 'none' })
      }
      return
    }

    this.setData({ sending: true })
    api.agentChat(message)
      .then(vo => {
        this.setData({
          agentInput: '',
          agentReply: vo.reply,
          unmatchedTip: vo.unmatched && vo.unmatched.length
            ? '有 ' + vo.unmatched.length + ' 个食物没匹配上'
            : ''
        })
        this.reload()
      })
      .catch(err => wx.showToast({ title: err.message || '助手暂时不可用', icon: 'none' }))
      .then(() => this.setData({ sending: false }))
  },

  goChat() {
    wx.switchTab({ url: '/pages/chat/chat' })
  }
})
