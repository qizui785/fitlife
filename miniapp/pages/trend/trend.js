const api = require('../../utils/api')

function shortDate(date) {
  if (!date) {
    return ''
  }
  return date.slice(5)
}

/** 圆角矩形路径，用于触摸高亮的数值气泡 */
function roundRect(ctx, x, y, w, h, r) {
  ctx.beginPath()
  ctx.moveTo(x + r, y)
  ctx.lineTo(x + w - r, y)
  ctx.arc(x + w - r, y + r, r, -Math.PI / 2, 0)
  ctx.lineTo(x + w, y + h - r)
  ctx.arc(x + w - r, y + h - r, r, 0, Math.PI / 2)
  ctx.lineTo(x + r, y + h)
  ctx.arc(x + r, y + h - r, r, Math.PI / 2, Math.PI)
  ctx.lineTo(x, y + r)
  ctx.arc(x + r, y + r, r, Math.PI, Math.PI * 1.5)
  ctx.closePath()
}

Page({
  data: {
    weight: '',
    bodyFat: '',
    points: [],
    records: [],
    summary: null,
    spanIndex: 1,
    spanOptions: [
      { label: '7天', days: 7, hint: '近 7 天累计变化' },
      { label: '30天', days: 30, hint: '近 30 天累计变化' },
      { label: '90天', days: 90, hint: '近 90 天累计变化' },
      { label: '全部', days: 3650, hint: '全部记录累计变化' }
    ]
  },

  onShow() {
    this.load()
  },

  onSpanChange(e) {
    const index = Number(e.currentTarget.dataset.index)
    if (index === this.data.spanIndex) {
      return
    }
    this.setData({ spanIndex: index }, () => this.load())
  },

  onWeightInput(e) {
    this.setData({ weight: e.detail.value })
  },

  onBodyFatInput(e) {
    this.setData({ bodyFat: e.detail.value })
  },

  load() {
    const span = this.data.spanOptions[this.data.spanIndex]
    return api.weightTrend(span.days)
      .then(list => {
        const points = list || []
        const records = points.slice().reverse()
        let summary = null
        if (points.length) {
          const first = Number(points[0].weightKg)
          const latest = Number(points[points.length - 1].weightKg)
          const delta = latest - first
          summary = {
            latest: latest.toFixed(1),
            deltaText: (delta > 0 ? '+' : delta < 0 ? '' : '') + delta.toFixed(1) + ' kg',
            deltaClass: delta > 0 ? 'up' : delta < 0 ? 'down' : 'flat'
          }
          if (!this.data.weight) {
            this.setData({ weight: latest.toFixed(1) })
          }
        }
        this.setData({ points, records, summary }, () => this.drawChart(points, -1))
      })
      .catch(err => wx.showToast({ title: err.message || '加载失败', icon: 'none' }))
  },

  saveWeight() {
    const weight = Number(this.data.weight)
    if (!weight || weight <= 0) {
      wx.showToast({ title: '请输入体重', icon: 'none' })
      return
    }
    const bodyFat = Number(this.data.bodyFat)
    api.saveWeight({
      weightKg: weight,
      bodyFatPct: bodyFat > 0 ? bodyFat : null,
      recordDate: api.today()
    }).then(() => {
      wx.showToast({ title: '已保存' })
      this.load()
    }).catch(err => wx.showToast({ title: err.message || '保存失败', icon: 'none' }))
  },

  onChartTouch(e) {
    const chart = this._chart
    if (!chart || !chart.coords.length || !e.touches || !e.touches.length) {
      return
    }
    const touch = e.touches[0]
    // 部分基础库给 touches[].x，部分只给 clientX，兜底用 canvas 左偏移换算
    const x = touch.x === undefined ? touch.clientX - (chart.left || 0) : touch.x
    let nearest = 0
    let best = Infinity
    chart.coords.forEach((c, i) => {
      const d = Math.abs(c.x - x)
      if (d < best) {
        best = d
        nearest = i
      }
    })
    this.drawChart(chart.list, nearest)
  },

  onChartEnd() {
    const chart = this._chart
    if (chart) {
      this.drawChart(chart.list, -1)
    }
  },

  /**
   * 折线图：Catmull-Rom 思路的水平中点贝塞尔平滑 + 渐变面积
   * activeIndex >= 0 时绘制垂直参考线与数值气泡
   */
  drawChart(points, activeIndex) {
    const list = points || []
    if (!list.length) {
      return
    }
    wx.createSelectorQuery()
      .select('#weightChart')
      .fields({ node: true, size: true, rect: true })
      .exec(res => {
        if (!res || !res[0] || !res[0].node) {
          return
        }
        const canvas = res[0].node
        const ctx = canvas.getContext('2d')
        const info = wx.getWindowInfo ? wx.getWindowInfo() : wx.getSystemInfoSync()
        const dpr = info.pixelRatio || 2
        const width = res[0].width
        const height = res[0].height

        const targetW = Math.round(width * dpr)
        if (canvas.width !== targetW) {
          canvas.width = targetW
          canvas.height = Math.round(height * dpr)
        }
        ctx.setTransform(1, 0, 0, 1, 0, 0)
        ctx.scale(dpr, dpr)
        ctx.clearRect(0, 0, width, height)

        const padL = 48
        const padR = 18
        const padT = 26
        const padB = 34
        const plotW = width - padL - padR
        const plotH = height - padT - padB

        const values = list.map(p => Number(p.weightKg))
        let min = Math.min.apply(null, values)
        let max = Math.max.apply(null, values)
        if (max - min < 1) {
          min -= 0.5
          max += 0.5
        } else {
          const pad = (max - min) * 0.16
          min -= pad
          max += pad
        }

        // 网格线与纵轴刻度
        ctx.strokeStyle = '#f0f3f8'
        ctx.lineWidth = 1
        ctx.fillStyle = '#a6abb5'
        ctx.font = '10px sans-serif'
        for (let i = 0; i < 4; i++) {
          const y = padT + plotH * i / 3
          ctx.beginPath()
          ctx.moveTo(padL, y)
          ctx.lineTo(padL + plotW, y)
          ctx.stroke()
          ctx.fillText((max - (max - min) * i / 3).toFixed(1), 6, y + 3)
        }

        const stepX = list.length > 1 ? plotW / (list.length - 1) : 0
        const coords = list.map((p, i) => ({
          x: list.length > 1 ? padL + stepX * i : padL + plotW / 2,
          y: padT + plotH * (1 - (Number(p.weightKg) - min) / (max - min))
        }))

        const tracePath = () => {
          ctx.beginPath()
          ctx.moveTo(coords[0].x, coords[0].y)
          for (let i = 0; i < coords.length - 1; i++) {
            const p0 = coords[i]
            const p1 = coords[i + 1]
            const mx = (p0.x + p1.x) / 2
            ctx.bezierCurveTo(mx, p0.y, mx, p1.y, p1.x, p1.y)
          }
        }

        // 渐变面积
        if (coords.length > 1) {
          const area = ctx.createLinearGradient(0, padT, 0, padT + plotH)
          area.addColorStop(0, 'rgba(47, 123, 246, 0.28)')
          area.addColorStop(1, 'rgba(47, 123, 246, 0)')
          tracePath()
          ctx.lineTo(coords[coords.length - 1].x, padT + plotH)
          ctx.lineTo(coords[0].x, padT + plotH)
          ctx.closePath()
          ctx.fillStyle = area
          ctx.fill()

          // 平滑曲线
          const line = ctx.createLinearGradient(padL, 0, padL + plotW, 0)
          line.addColorStop(0, '#5b9bff')
          line.addColorStop(1, '#2f7bf6')
          tracePath()
          ctx.strokeStyle = line
          ctx.lineWidth = 2.6
          ctx.lineJoin = 'round'
          ctx.lineCap = 'round'
          ctx.stroke()
        }

        // 数据点
        for (let i = 0; i < coords.length; i++) {
          const point = coords[i]
          const active = i === activeIndex
          ctx.beginPath()
          ctx.arc(point.x, point.y, active ? 5.4 : 3.4, 0, Math.PI * 2)
          ctx.fillStyle = '#ffffff'
          ctx.fill()
          ctx.strokeStyle = active ? '#1e5fd8' : '#2f7bf6'
          ctx.lineWidth = active ? 2.8 : 2
          ctx.stroke()
        }

        // 触摸高亮：垂直参考线 + 数值气泡
        if (activeIndex >= 0 && coords[activeIndex]) {
          const point = coords[activeIndex]
          ctx.save()
          ctx.setLineDash([4, 4])
          ctx.strokeStyle = 'rgba(47, 123, 246, 0.45)'
          ctx.lineWidth = 1
          ctx.beginPath()
          ctx.moveTo(point.x, padT)
          ctx.lineTo(point.x, padT + plotH)
          ctx.stroke()
          ctx.restore()

          const text = Number(values[activeIndex]).toFixed(1) + ' kg'
          ctx.font = 'bold 11px sans-serif'
          const tw = ctx.measureText(text).width
          let bx = point.x - tw / 2 - 9
          bx = Math.max(padL - 26, Math.min(bx, width - padR - tw - 20))
          const by = Math.max(2, point.y - 38)
          ctx.fillStyle = 'rgba(28, 34, 48, 0.9)'
          roundRect(ctx, bx, by, tw + 18, 23, 11)
          ctx.fill()
          ctx.fillStyle = '#ffffff'
          ctx.fillText(text, bx + 9, by + 15.6)
        }

        // 首尾日期
        ctx.fillStyle = '#a6abb5'
        ctx.font = '10px sans-serif'
        ctx.fillText(shortDate(list[0].recordDate), padL, height - 12)
        const lastLabel = shortDate(list[list.length - 1].recordDate)
        const lastWidth = ctx.measureText(lastLabel).width
        ctx.fillText(lastLabel, padL + plotW - lastWidth, height - 12)

        this._chart = { list, coords, left: res[0].left || 0 }
      })
  }
})
