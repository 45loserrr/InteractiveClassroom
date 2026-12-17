const session = require('./utils/session')

App({
  globalData: {
    token: '',
    userInfo: null
  },

  onLaunch() {
    this.globalData.token = session.getToken()
    this.globalData.userInfo = session.getUser()
  },

  onShow() {
    this.globalData.token = session.getToken()
    this.globalData.userInfo = session.getUser()
  },

  onError(error) {
    console.error('[app] error:', error)
  },

  onUnhandledRejection(res) {
    console.error('[app] unhandled rejection:', res && res.reason)
  }
})
