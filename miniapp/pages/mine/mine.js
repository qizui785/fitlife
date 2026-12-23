const api = require('../../utils/api')

const GENDERS = ['未知', '男', '女']
const ACTIVITIES = ['久坐', '轻度活动', '中度活动', '高强度']
const GOALS = ['减脂', '维持', '增肌']

Page({
  data: {
    baseUrl: api.BASE_URL,
    form: {
      nickname: '',
      birthYear: '',
      heightCm: '',
      targetWeightKg: ''
    },
    genderOptions: GENDERS,
    activityOptions: ACTIVITIES,
    goalOptions: GOALS,
    genderIndex: 0,
    activityIndex: 1,
    goalIndex: 0,
    avatarText: 'F',
    subTitle: '',
    target: null,
    saving: false
  },

  onShow() {
    this.load()
  },

  load() {
    return Promise.all([api.me(), api.target()])
      .then(([user, target]) => {
        const name = user.nickname || '未命名用户'
        this.setData({
          form: {
            nickname: user.nickname || '',
            birthYear: user.birthYear ? String(user.birthYear) : '',
            heightCm: user.heightCm ? String(Number(user.heightCm)) : '',
            targetWeightKg: user.targetWeightKg ? String(Number(user.targetWeightKg)) : ''
          },
          genderIndex: user.gender || 0,
          activityIndex: (user.activityLevel || 2) - 1,
          goalIndex: (user.goalType || 1) - 1,
          avatarText: name.slice(0, 1).toUpperCase(),
          subTitle: [GENDERS[user.gender || 0], GOALS[(user.goalType || 1) - 1], ACTIVITIES[(user.activityLevel || 2) - 1]].join(' · '),
          target
        })
      })
      .catch(err => wx.showToast({ title: err.message || '加载失败', icon: 'none' }))
  },

  onNicknameInput(e) {
    this.setData({ 'form.nickname': e.detail.value })
  },

  onBirthYearInput(e) {
    this.setData({ 'form.birthYear': e.detail.value })
  },

  onHeightInput(e) {
    this.setData({ 'form.heightCm': e.detail.value })
  },

  onTargetWeightInput(e) {
    this.setData({ 'form.targetWeightKg': e.detail.value })
  },

  onGenderChange(e) {
    this.setData({ genderIndex: Number(e.detail.value) })
  },

  onActivityChange(e) {
    this.setData({ activityIndex: Number(e.detail.value) })
  },

  onGoalChange(e) {
    this.setData({ goalIndex: Number(e.detail.value) })
  },

  saveProfile() {
    const form = this.data.form
    const birthYear = Number(form.birthYear)
    const heightCm = Number(form.heightCm)
    if (!birthYear || birthYear < 1900) {
      wx.showToast({ title: '请填写出生年份', icon: 'none' })
      return
    }
    if (!heightCm || heightCm < 100) {
      wx.showToast({ title: '请填写身高', icon: 'none' })
      return
    }

    this.setData({ saving: true })
    api.updateProfile({
      nickname: form.nickname,
      gender: this.data.genderIndex,
      birthYear,
      heightCm,
      activityLevel: this.data.activityIndex + 1,
      goalType: this.data.goalIndex + 1,
      targetWeightKg: Number(form.targetWeightKg) > 0 ? Number(form.targetWeightKg) : null
    })
      .then(() => {
        wx.showToast({ title: '已保存' })
        this.load()
      })
      .catch(err => wx.showToast({ title: err.message || '保存失败', icon: 'none' }))
      .then(() => this.setData({ saving: false }))
  },

  recalcTarget() {
    api.recalcTarget()
      .then(target => {
        this.setData({ target })
        wx.showToast({ title: '已重算' })
      })
      .catch(err => wx.showToast({ title: err.message || '重算失败', icon: 'none' }))
  },

  clearMemory() {
    wx.showModal({
      title: '清空记忆',
      content: '删除后端保存的多轮对话上下文，饮食记录不受影响。',
      success: res => {
        if (!res.confirm) {
          return
        }
        api.clearAgentMemory()
          .then(() => wx.showToast({ title: '已清空' }))
          .catch(err => wx.showToast({ title: err.message || '清空失败', icon: 'none' }))
      }
    })
  },

  relogin() {
    api.clearToken()
    api.login()
      .then(() => wx.showToast({ title: '已重新登录' }))
      .catch(err => wx.showToast({ title: err.message || '登录失败', icon: 'none' }))
  },

  openAbout() {
    wx.navigateTo({ url: '/pages/about/about' })
  }
})
