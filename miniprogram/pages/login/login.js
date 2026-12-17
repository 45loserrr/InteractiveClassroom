const config = require('../../utils/config')
const session = require('../../utils/session')
const auth = require('../../utils/auth')
const request = require('../../utils/request')

const demoAccounts = config.DEMO_ACCOUNTS.map(function (item) {
  return Object.assign({}, item, { initial: item.name.slice(0, 1) })
})

Page({
  data: {
    username: 'stu01',
    password: config.DEMO_PASSWORD,
    demoAccounts: demoAccounts,
    loading: false,
    checking: false,
    showPassword: false,
    error: '',
    expired: false
  },

  async onLoad(options) {
    request.resetAuthRedirect()
    const expired = !!(options && options.expired === '1')
    this.setData({ expired: expired })
    if (expired) this.setData({ error: '登录已过期，请重新登录' })

    // 已有 token：先用 /getInfo 校验，仍有效且是学生则直接进入首页
    if (session.getToken()) {
      this.setData({ checking: true, error: '' })
      try {
        await auth.restoreSession()
        wx.switchTab({ url: '/pages/index/index' })
      } catch (e) {
        const message = expired ? '登录已过期，请重新登录' : ((e && e.message) || '登录状态已失效，请重新登录')
        this.setData({ error: message })
      } finally {
        this.setData({ checking: false })
      }
    }
  },

  onUsernameInput(e) {
    this.setData({ username: e.detail.value, error: '' })
  },

  onPasswordInput(e) {
    this.setData({ password: e.detail.value, error: '' })
  },

  togglePassword() {
    this.setData({ showPassword: !this.data.showPassword })
  },

  fillDemo(e) {
    const username = e.currentTarget.dataset.username
    if (!username) return
    this.setData({ username: username, password: config.DEMO_PASSWORD, error: '' })
  },

  async submitLogin() {
    if (this.data.loading || this.data.checking) return
    const username = String(this.data.username || '').trim()
    const password = String(this.data.password || '')
    if (!username) {
      this.setData({ error: '请输入学生账号' })
      return
    }
    if (!password) {
      this.setData({ error: '请输入密码' })
      return
    }
    this.setData({ loading: true, error: '' })
    try {
      await auth.loginAsStudent(username, password)
      wx.showToast({ title: '登录成功', icon: 'success', duration: 900 })
      wx.switchTab({ url: '/pages/index/index' })
    } catch (e) {
      this.setData({ error: (e && e.message) || '登录失败，请检查账号和密码' })
    } finally {
      this.setData({ loading: false })
    }
  }
})
