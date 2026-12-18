const session = require('../../utils/session')
const auth = require('../../utils/auth')
const api = require('../../utils/api')

Page({
  data: {
    user: {},
    displayName: '同学',
    avatarText: '同',
    oldPassword: '',
    newPassword: '',
    confirmPassword: '',
    pwdError: '',
    pwdMessage: '',
    pwdSaving: false,
    loggingOut: false
  },

  onShow() {
    if (!auth.ensureAuth()) return
    this.loadUser()
  },

  loadUser() {
    const user = session.getUser() || {}
    const name = user.nickName || user.userName || '同学'
    this.setData({
      user: user,
      displayName: name,
      avatarText: name.slice(0, 1)
    })
  },

  onOldInput(e) {
    this.setData({ oldPassword: e.detail.value, pwdError: '', pwdMessage: '' })
  },

  onNewInput(e) {
    this.setData({ newPassword: e.detail.value, pwdError: '', pwdMessage: '' })
  },

  onConfirmInput(e) {
    this.setData({ confirmPassword: e.detail.value, pwdError: '', pwdMessage: '' })
  },

  async submitPassword() {
    if (this.data.pwdSaving) return
    const oldPassword = this.data.oldPassword
    const newPassword = this.data.newPassword
    const confirmPassword = this.data.confirmPassword
    if (!oldPassword || !newPassword) {
      this.setData({ pwdError: '原密码和新密码都不能为空', pwdMessage: '' })
      return
    }
    if (newPassword.length < 6 || newPassword.length > 20) {
      this.setData({ pwdError: '新密码长度要在 6 到 20 位之间', pwdMessage: '' })
      return
    }
    if (newPassword !== confirmPassword) {
      this.setData({ pwdError: '两次输入的新密码不一致', pwdMessage: '' })
      return
    }
    const user = this.data.user || {}
    this.setData({ pwdSaving: true, pwdError: '', pwdMessage: '' })
    try {
      await api.changePassword({
        userId: Number(user.userId),
        oldPassword: oldPassword,
        newPassword: newPassword
      }, { silent: true })
      this.setData({ oldPassword: '', newPassword: '', confirmPassword: '', pwdMessage: '密码修改成功' })
    } catch (e) {
      this.setData({ pwdError: (e && e.message) || '密码修改失败' })
    } finally {
      this.setData({ pwdSaving: false })
    }
  },

  async logoutTap() {
    if (this.data.loggingOut) return
    const confirmed = await new Promise(function (resolve) {
      wx.showModal({
        title: '退出登录',
        content: '确定退出当前学生账号吗？',
        confirmText: '退出',
        success: function (r) { resolve(!!r.confirm) },
        fail: function () { resolve(false) }
      })
    })
    if (!confirmed) return
    this.setData({ loggingOut: true })
    await auth.logout()
    this.setData({ loggingOut: false })
    wx.reLaunch({ url: '/pages/login/login' })
  },

  async onPullDownRefresh() {
    this.loadUser()
    wx.stopPullDownRefresh()
  }
})
