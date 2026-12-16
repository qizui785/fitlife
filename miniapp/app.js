const api = require('./utils/api')

App({
  globalData: {
    user: null
  },

  onLaunch() {
    const cached = wx.getStorageSync('fitlife_user')
    if (cached) {
      this.globalData.user = cached
    }
    // 静默登录：拿到 token 后所有页面直接用，失败不打扰用户，页面请求时会再试
    api.login()
      .then(res => {
        this.globalData.user = res.user
      })
      .catch(err => {
        console.warn('[fitlife] 登录失败，检查后端是否已启动', err)
      })
  }
})
