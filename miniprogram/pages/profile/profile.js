const config = require('../../utils/config')
const session = require('../../utils/session')
const auth = require('../../utils/auth')
const api = require('../../utils/api')

function buildMenus(info) {
  const parts = []
  if (info.unread > 0) parts.push('有 ' + info.unread + ' 条未读消息')
  if (info.todoUndone > 0) parts.push(info.todoUndone + ' 项待办未完成')
  return [
    {
      key: 'grades', title: '我的成绩', desc: '查看已公示成绩与逐题明细', icon: '🏆',
      tone: 'tone-purple', url: '/pages/grades/grades'
    },
    {
      key: 'practice', title: '在线练习', desc: '自由练习，提交后立即查看解析', icon: '✏️',
      tone: 'tone-green', url: '/pages/practice/practice'
    },
    {
      key: 'answer', title: '课堂答题', desc: '随堂作答、我的记录与错题本', icon: '📝',
      tone: 'tone-blue', url: '/pages/answer/answer'
    },
    {
      key: 'files', title: '课件与附件', desc: '查看并下载当前课堂共享资料', icon: '📎',
      tone: 'tone-teal', url: '/pages/files/files'
    },
    {
      key: 'mood', title: '课堂心情', desc: '匿名表达此刻的心情', icon: '😊',
      tone: 'tone-pink', url: '/pages/mood/mood'
    },
    {
      key: 'messages', title: '消息与待办', desc: parts.length ? parts.join('，') : '查看通知消息与个人待办', icon: '🔔',
      tone: 'tone-red', url: '/pages/messages/messages', badge: info.unread > 0 ? (info.unread > 99 ? '99+' : String(info.unread)) : ''
    }
  ]
}

Page({
  data: {
    user: {},
    displayName: '同学',
    avatarText: '同',
    classroom: { id: 1, name: '软件工程', code: 'DEMO01' },
    stats: { checkinTotal: 0, answerTotal: 0, rateText: '—', unread: 0 },
    statsError: '',
    menus: buildMenus({ unread: 0, todoUndone: 0 }),
    version: config.APP_VERSION,
    loggingOut: false
  },

  onShow() {
    if (!auth.ensureAuth()) return Promise.resolve()
    const user = session.getUser() || {}
    const name = user.nickName || user.userName || '同学'
    this.setData({
      user: user,
      displayName: name,
      avatarText: name.slice(0, 1),
      classroom: session.getCurrentClassroom()
    })
    return this.loadStats()
  },

  async loadStats() {
    const user = session.getUser() || {}
    const studentId = Number(user.userId) || 0
    const opts = { silent: true }
    const results = await Promise.all([
      formatSettle(api.myCheckinStats(opts)),
      studentId ? formatSettle(api.myAnswers(studentId, opts)) : Promise.resolve({ ok: false }),
      formatSettle(api.unreadCount(opts)),
      formatSettle(api.todoStats(opts))
    ])
    const ck = results[0]
    const ans = results[1]
    const un = results[2]
    const td = results[3]
    const checkinTotal = ck.ok && ck.data && ck.data.data ? (Number(ck.data.data.total) || 0) : 0
    const ad = ans.ok && ans.data && ans.data.data ? ans.data.data : null
    const answerTotal = ad ? (Number(ad.total) || 0) : 0
    const rate = ad && ad.rate != null ? Number(ad.rate) : 0
    const unread = un.ok && un.data ? (Number(un.data.data) || 0) : 0
    const todoUndone = td.ok && td.data && td.data.data ? (Number(td.data.data.undone) || 0) : 0
    const allFailed = !ck.ok && !ans.ok && !un.ok && !td.ok

    this.setData({
      stats: {
        checkinTotal: checkinTotal,
        answerTotal: answerTotal,
        rateText: answerTotal > 0 ? rate + '%' : '—',
        unread: unread
      },
      statsError: allFailed ? '学习数据加载失败，请下拉刷新重试' : '',
      menus: buildMenus({ unread: unread, todoUndone: todoUndone })
    })
  },

  async refresh() {
    await this.loadStats()
    if (!this.data.statsError) wx.showToast({ title: '已刷新', icon: 'none', duration: 1000 })
  },

  goMenu(e) {
    const url = e.currentTarget.dataset.url
    if (!url) return
    wx.navigateTo({ url: url })
  },

  goCheckin() {
    wx.switchTab({ url: '/pages/checkin/checkin' })
  },

  copyCode() {
    const code = this.data.classroom && this.data.classroom.code
    if (!code) {
      wx.showToast({ title: '暂无课堂口令记录，请到签到页输入口令', icon: 'none' })
      return
    }
    wx.setClipboardData({
      data: code,
      success() {
        wx.showToast({ title: '已复制课堂口令', icon: 'none' })
      }
    })
  },

  async logoutTap() {
    if (this.data.loggingOut) return
    const confirmed = await new Promise(function (resolve) {
      wx.showModal({
        title: '退出登录',
        content: '确定退出当前学生账号吗？退出后需要重新输入账号密码。',
        confirmText: '退出',
        confirmColor: '#E5484D',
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
    const user = session.getUser() || {}
    const name = user.nickName || user.userName || '同学'
    this.setData({
      user: user,
      displayName: name,
      avatarText: name.slice(0, 1),
      classroom: session.getCurrentClassroom()
    })
    await this.loadStats()
    wx.stopPullDownRefresh()
  }
})

function formatSettle(promise) {
  return Promise.resolve(promise).then(
    function (data) { return { ok: true, data: data } },
    function (error) { return { ok: false, error: error } }
  )
}
