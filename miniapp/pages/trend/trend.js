const api = require('../../utils/api')

function shortDate(date) {
  if (!date) {
    return ''
  }
  return date.slice(5)
}

Page({
  data: {
    weight: '',
    bodyFat: '',
    points: [],
    records: [],
    summary: null
  },

  onShow() {
    this.load()
  },

  onWeightInput(e) {
    this.setData({ weight: e.detail.value })
  },

  onBodyFatInput(e) {
    this.setData({ bodyFat: e.detail.value })
  },

  load() {
    return api.weightTrend(30)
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
            deltaText: (delta > 0 ? '↑ ' : delta < 0 ? '↓ ' : '') + Math.abs(delta).toFixed(1) + ' kg',
            deltaClass: delta > 0 ? 'up' : 'down'
          }
          if (!this.data.weight) {
            this.setData({ weight: latest.toFixed(1) })
          }
        }
        this.setData({ points, records, summary }, () => this.drawChart(points))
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

  drawChart(points) {
    wx.createSelectorQuery()
      .select('#weightChart')
      .fields({ node: true, size: true })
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

        canvas.width = width * dpr
        canvas.height = height * dpr
        ctx.setTransform(1, 0, 0, 1, 0, 0)
        ctx.scale(dpr, dpr)
        ctx.clearRect(0, 0, width, height)

        if (!points.length) {
          return
        }

        const left = 46
        const right = 16
        const top = 24
        const bottom = 30
        const plotW = width - left - right
        const plotH = height - top - bottom

        const values = points.map(p => Number(p.weightKg))
        let min = Math.min.apply(null, values)
        let max = Math.max.apply(null, values)
        if (max - min < 1) {
          min = min - 0.5
          max = max + 0.5
        }

        // 三条参考线 + 刻度
        ctx.strokeStyle = '#eef1f6'
        ctx.lineWidth = 1
        ctx.fillStyle = '#a6abb5'
        ctx.font = '10px sans-serif'
        for (let i = 0; i < 3; i++) {
          const y = top + plotH * i / 2
          ctx.beginPath()
          ctx.moveTo(left, y)
          ctx.lineTo(left + plotW, y)
          ctx.stroke()
          const label = (max - (max - min) * i / 2).toFixed(1)
          ctx.fillText(label, 4, y + 3)
        }

        const stepX = points.length > 1 ? plotW / (points.length - 1) : 0
        const coords = points.map((p, index) => ({
          x: points.length > 1 ? left + stepX * index : left + plotW / 2,
          y: top + plotH * (1 - (Number(p.weightKg) - min) / (max - min))
        }))

        // 折线
        ctx.strokeStyle = '#2f7bf6'
        ctx.lineWidth = 2
        ctx.beginPath()
        coords.forEach((point, index) => {
          if (index === 0) {
            ctx.moveTo(point.x, point.y)
          } else {
            ctx.lineTo(point.x, point.y)
          }
        })
        ctx.stroke()

        // 数据点
        coords.forEach(point => {
          ctx.beginPath()
          ctx.arc(point.x, point.y, 3, 0, Math.PI * 2)
          ctx.fillStyle = '#ffffff'
          ctx.fill()
          ctx.strokeStyle = '#2f7bf6'
          ctx.lineWidth = 2
          ctx.stroke()
        })

        // 首尾日期
        ctx.fillStyle = '#a6abb5'
        ctx.font = '10px sans-serif'
        ctx.fillText(shortDate(points[0].recordDate), left, height - 10)
        const lastLabel = shortDate(points[points.length - 1].recordDate)
        const lastWidth = ctx.measureText(lastLabel).width
        ctx.fillText(lastLabel, left + plotW - lastWidth, height - 10)
      })
  }
})
