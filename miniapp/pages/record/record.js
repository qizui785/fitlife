const api = require('../../utils/api')

const MEALS = ['早餐', '午餐', '晚餐', '加餐']

function defaultMealIndex() {
  const hour = new Date().getHours()
  if (hour < 10) return 0
  if (hour < 15) return 1
  if (hour < 21) return 2
  return 3
}

function round(n) {
  return Math.round(n * 10) / 10
}

Page({
  data: {
    keyword: '',
    results: [],
    searching: false,
    logs: [],
    totalKcal: 0,
    selected: null,
    grams: '',
    mealNames: MEALS,
    mealIndex: defaultMealIndex(),
    previewKcal: 0
  },

  onShow() {
    this.loadLogs()
    if (!this.data.results.length) {
      this.doSearch()
    }
  },

  onKeywordInput(e) {
    this.setData({ keyword: e.detail.value })
  },

  doSearch() {
    this.setData({ searching: true })
    api.searchFood(this.data.keyword)
      .then(list => this.setData({ results: list || [], searching: false }))
      .catch(err => {
        this.setData({ searching: false })
        wx.showToast({ title: err.message || '搜索失败', icon: 'none' })
      })
  },

  chooseFood(e) {
    const id = Number(e.currentTarget.dataset.id)
    const food = this.data.results.filter(item => item.id === id)[0]
    if (!food) {
      return
    }
    const grams = String(food.unitGrams || 100)
    this.setData({
      selected: food,
      grams,
      previewKcal: this.calcPreview(food, grams)
    })
  },

  closeSheet() {
    this.setData({ selected: null })
  },

  onGramsInput(e) {
    const grams = e.detail.value
    this.setData({
      grams,
      previewKcal: this.calcPreview(this.data.selected, grams)
    })
  },

  calcPreview(food, grams) {
    if (!food) {
      return 0
    }
    const weight = Number(grams)
    if (!weight || weight <= 0) {
      return 0
    }
    return round((Number(food.kcal100g) || 0) * weight / 100)
  },

  onMealChange(e) {
    this.setData({ mealIndex: Number(e.detail.value) })
  },

  confirmAdd() {
    const food = this.data.selected
    const grams = Number(this.data.grams)
    if (!food) {
      return
    }
    if (!grams || grams <= 0) {
      wx.showToast({ title: '克数要大于 0', icon: 'none' })
      return
    }

    api.addFoodLog({
      foodId: food.id,
      amountG: grams,
      meal: this.data.mealIndex + 1
    }).then(() => {
      this.setData({ selected: null })
      wx.showToast({ title: '已记录' })
      this.loadLogs()
    }).catch(err => wx.showToast({ title: err.message || '记录失败', icon: 'none' }))
  },

  loadLogs() {
    return api.logs(api.today())
      .then(list => {
        const logs = (list || []).map(log => {
          log.mealName = MEALS[log.meal - 1] || '加餐'
          return log
        })
        const total = logs.reduce((sum, log) => sum + (Number(log.kcal) || 0), 0)
        this.setData({ logs, totalKcal: Math.round(total) })
      })
      .catch(err => wx.showToast({ title: err.message || '加载失败', icon: 'none' }))
  },

  removeLog(e) {
    const id = Number(e.currentTarget.dataset.id)
    wx.showModal({
      title: '删除记录',
      content: '删除后今日汇总会同步更新',
      success: res => {
        if (!res.confirm) {
          return
        }
        api.removeFoodLog(id)
          .then(() => {
            wx.showToast({ title: '已删除' })
            this.loadLogs()
          })
          .catch(err => wx.showToast({ title: err.message || '删除失败', icon: 'none' }))
      }
    })
  }
})
