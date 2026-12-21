const api = require('../../utils/api')

const MEAL_NAMES = { 1: '早餐', 2: '午餐', 3: '晚餐', 4: '加餐' }
const MEAL_COLORS = { 1: '#f59e0b', 2: '#4f6bff', 3: '#8b5cf6', 4: '#10b981' }
const WEEK_LABELS = ['日', '一', '二', '三', '四', '五', '六']

function pad(n) {
  return n < 10 ? '0' + n : '' + n
}

function fmt(date) {
  return date.getFullYear() + '-' + pad(date.getMonth() + 1) + '-' + pad(date.getDate())
}

/** 日期标签：今天 / 昨天 / 12月19日 */
function dateLabelOf(date) {
  const today = new Date()
  if (fmt(date) === fmt(today)) {
    return '今天'
  }
  const yest = new Date(today.getFullYear(), today.getMonth(), today.getDate() - 1)
  if (fmt(date) === fmt(yest)) {
    return '昨天'
  }
  return (date.getMonth() + 1) + '月' + date.getDate() + '日'
}

function num(value) {
  const n = Number(value)
  return isNaN(n) ? 0 : n
}

Page({
  data: {
    loading: true,
    currentDate: '',
    dateLabel: '',
    maxDate: '',
    isToday: true,
    board: { targetKcal: 0, intakeKcal: 0, remainKcal: 0, logCount: 0 },
    intakeText: '0',
    targetText: '0',
    remainText: '0',
    over: false,
    macros: [],
    groups: [],
    weekBars: [],
    weekAvg: 0,
    weekDays: 0,
    agentInput: '',
    agentReply: '',
    unmatchedTip: '',
    sending: false
  },

  onLoad() {
    const now = new Date()
    this.setData({
      currentDate: fmt(now),
      dateLabel: dateLabelOf(now),
      maxDate: fmt(now)
    })
  },

  onShow() {
    this.reload()
    this.loadWeek()
  },

  onPullDownRefresh() {
    this.reload().then(() => wx.stopPullDownRefresh())
  },

  reload(date) {
    const target = date || this.data.currentDate || api.today()
    return Promise.all([api.board(target), api.logs(target)])
      .then(([board, logs]) => {
        const targetKcal = num(board.targetKcal)
        const intake = num(board.intakeKcal)
        const over = targetKcal > 0 && intake > targetKcal
        const remain = num(board.remainKcal)

        const macros = [
          { name: '蛋白质', intake: num(board.proteinIntake), target: num(board.proteinTarget), color: '#8b5cf6' },
          { name: '碳水', intake: num(board.carbsIntake), target: num(board.carbsTarget), color: '#f59e0b' },
          { name: '脂肪', intake: num(board.fatIntake), target: num(board.fatTarget), color: '#06b6d4' }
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
            targetText: String(Math.round(targetKcal)),
            remainText: '0'
          },
          () => {
            this.drawRing(targetKcal > 0 ? Math.min(intake / targetKcal, 1) : 0, over)
            this.countNumbers(Math.round(intake), Math.abs(Math.round(remain)))
          }
        )
      })
      .catch(err => {
        this.setData({ loading: false })
        wx.showToast({ title: err.message || '加载失败', icon: 'none' })
      })
  },

  /** 最近 7 天（含今天）：并发拉每日汇总，画成柱状条 */
  loadWeek() {
    const today = new Date()
    const todayStr = fmt(today)
    const days = []
    for (let i = 6; i >= 0; i--) {
      const d = new Date(today.getFullYear(), today.getMonth(), today.getDate() - i)
      days.push({
        date: fmt(d),
        label: WEEK_LABELS[d.getDay()]
      })
    }

    return Promise.all(days.map(day => api.board(day.date).catch(() => null)))
      .then(list => {
        const bars = days.map((day, index) => {
          const board = list[index]
          const intake = board ? num(board.intakeKcal) : 0
          const target = board ? num(board.targetKcal) : 0
          const ratio = target > 0 ? Math.min(intake / target, 1) : 0
          return {
            date: day.date,
            label: day.label,
            isToday: day.date === todayStr,
            intake: Math.round(intake),
            over: target > 0 && intake > target,
            empty: intake <= 0,
            height: intake <= 0 ? 6 : Math.max(Math.round(ratio * 100), 10)
          }
        })
        const active = bars.filter(bar => bar.intake > 0)
        const avg = active.length
          ? Math.round(active.reduce((sum, bar) => sum + bar.intake, 0) / active.length)
          : 0
        this.setData({ weekBars: bars, weekAvg: avg, weekDays: active.length })
      })
  },

  /* ---------------------------- 日期切换 ---------------------------- */

  selectDate(value) {
    if (!value || value === this.data.currentDate) {
      return
    }
    const parts = value.split('-')
    const picked = new Date(Number(parts[0]), Number(parts[1]) - 1, Number(parts[2]))
    this.setData({
      currentDate: value,
      dateLabel: dateLabelOf(picked),
      isToday: value === api.today(),
      maxDate: api.today()
    }, () => this.reload(value))
  },

  /** 日期选择器直接跳到任意一天，省去一天天滑动 */
  onDatePick(e) {
    this.selectDate(e.detail.value)
  },

  /** 点击周视图的柱子跳到对应日期 */
  goDate(e) {
    this.selectDate(e.currentTarget.dataset.date)
  },

  shiftDate(delta) {
    const parts = (this.data.currentDate || api.today()).split('-')
    const cur = new Date(Number(parts[0]), Number(parts[1]) - 1, Number(parts[2]))
    cur.setDate(cur.getDate() + delta)
    const next = fmt(cur)
    if (next > api.today()) {
      return
    }
    this.setData({
      currentDate: next,
      dateLabel: dateLabelOf(cur),
      isToday: next === api.today()
    }, () => this.reload(next))
  },

  prevDay() {
    this.shiftDate(-1)
  },

  nextDay() {
    this.shiftDate(1)
  },

  onTouchStart(e) {
    this._touchX = e.touches && e.touches.length ? e.touches[0].clientX : null
  },

  onTouchEnd(e) {
    if (this._touchX === null || this._touchX === undefined) {
      return
    }
    const endX = e.changedTouches && e.changedTouches.length ? e.changedTouches[0].clientX : this._touchX
    const dx = endX - this._touchX
    this._touchX = null
    if (Math.abs(dx) < 60) {
      return
    }
    // 右滑看更早的日期，左滑回今天
    this.shiftDate(dx > 0 ? -1 : 1)
  },

  /* ---------------------------- 数值动画 ---------------------------- */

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

  /** 环形进度：紫→青渐变，超额时转橙→红 */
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

        const targetSize = Math.round(size * dpr)
        if (canvas.width !== targetSize) {
          canvas.width = targetSize
          canvas.height = targetSize
        }
        ctx.setTransform(1, 0, 0, 1, 0, 0)
        ctx.scale(dpr, dpr)

        const center = size / 2
        const radius = center - 11
        const lineWidth = 13

        const gradient = ctx.createLinearGradient(0, 0, size, size)
        if (over) {
          gradient.addColorStop(0, '#fbbf24')
          gradient.addColorStop(1, '#f43f5e')
        } else {
          gradient.addColorStop(0, '#a78bfa')
          gradient.addColorStop(0.55, '#60a5fa')
          gradient.addColorStop(1, '#22d3ee')
        }

        const paint = value => {
          ctx.clearRect(0, 0, size, size)
          ctx.lineCap = 'round'
          ctx.lineWidth = lineWidth

          ctx.beginPath()
          ctx.arc(center, center, radius, 0, Math.PI * 2)
          ctx.strokeStyle = 'rgba(255, 255, 255, 0.16)'
          ctx.stroke()

          if (value > 0.001) {
            const start = -Math.PI / 2
            ctx.beginPath()
            ctx.arc(center, center, radius, start, start + Math.PI * 2 * value)
            ctx.strokeStyle = gradient
            ctx.stroke()
          }
        }

        const duration = 760
        let begin = 0
        const step = ts => {
          if (!begin) {
            begin = ts
          }
          const t = Math.min((ts - begin) / duration, 1)
          paint(ratio * (1 - Math.pow(1 - t, 3)))
          if (t < 1) {
            canvas.requestAnimationFrame(step)
          }
        }
        canvas.requestAnimationFrame(step)
      })
  },

  /* ---------------------------- 交互 ---------------------------- */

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
        const patch = {
          agentInput: '',
          agentReply: vo.reply,
          unmatchedTip: vo.unmatched && vo.unmatched.length
            ? '有 ' + vo.unmatched.length + ' 个食物没匹配上'
            : ''
        }
        // 记录一律落到今天，当前若停在历史日期则自动跳回，否则看不到刚记的内容
        let date = this.data.currentDate
        if (!this.data.isToday) {
          const now = new Date()
          date = fmt(now)
          patch.currentDate = date
          patch.dateLabel = dateLabelOf(now)
          patch.isToday = true
          patch.maxDate = date
          wx.showToast({ title: '已记录到今天', icon: 'none' })
        }
        this.setData(patch, () => {
          this.reload(date)
          this.loadWeek()
        })
      })
      .catch(err => wx.showToast({ title: err.message || '助手暂时不可用', icon: 'none' }))
      .then(() => this.setData({ sending: false }))
  },

  goChat() {
    wx.switchTab({ url: '/pages/chat/chat' })
  }
})
