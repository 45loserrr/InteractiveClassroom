const session = require('../../utils/session')
const auth = require('../../utils/auth')
const api = require('../../utils/api')
const format = require('../../utils/format')

function dataOf(result, fallback) {
  if (result && result.ok && result.data && result.data.data !== null && result.data.data !== undefined) {
    return result.data.data
  }
  return fallback
}

function buildModules(info) {
  return [
    {
      key: 'checkin', title: '课堂签到', desc: '口令入课 · 签到记录', icon: '📍',
      tone: 'tone-orange', url: '/pages/checkin/checkin', tab: true
    },
    {
      key: 'answer', title: '课堂答题', desc: info.answerTotal > 0 ? '已答 ' + info.answerTotal + ' 题 · 正确率 ' + info.answerRate + '%' : '随堂作答 · 错题本',
      icon: '📝', tone: 'tone-blue', url: '/pages/answer/answer'
    },
    {
      key: 'practice', title: '在线练习', desc: '自由练习 · 即时解析', icon: '✏️',
      tone: 'tone-green', url: '/pages/practice/practice'
    },
    {
      key: 'homework', title: '我的作业', desc: '作业提交 · 得分评语', icon: '📚',
      tone: 'tone-yellow', url: '/pages/homework/homework', tab: true,
      badge: info.pendingHomework > 0 ? String(info.pendingHomework) : '', badgeTone: 'orange'
    },
    {
      key: 'grades', title: '我的成绩', desc: '公示成绩 · 逐题明细', icon: '🏆',
      tone: 'tone-purple', url: '/pages/grades/grades',
      badge: info.gradesCount > 0 ? String(info.gradesCount) : '', badgeTone: 'purple'
    },
    {
      key: 'mood', title: '课堂心情', desc: '匿名反馈 · 轻松表达', icon: '😊',
      tone: 'tone-pink', url: '/pages/mood/mood',
      badge: info.moodActive ? '进行中' : '', badgeTone: 'green'
    },
    {
      key: 'files', title: '课件与附件', desc: '课堂资料 · 随时下载', icon: '📎',
      tone: 'tone-teal', url: '/pages/files/files'
    },
    {
      key: 'messages', title: '消息与待办', desc: '通知消息 · 个人待办', icon: '🔔',
      tone: 'tone-red', url: '/pages/messages/messages',
      badge: info.unread > 0 ? String(info.unread) : '', badgeTone: 'red'
    }
  ]
}

Page({
  data: {
    displayName: '同学',
    avatarText: '同',
    greeting: '你好',
    today: '',
    classroom: { id: 1, name: '软件工程', code: 'DEMO01' },
    stats: { total: 0, monthCount: 0, lastTime: '', lastClassroomName: '' },
    unread: 0,
    todoUndone: 0,
    pendingHomework: 0,
    answerTotal: 0,
    answerRate: null,
    modules: [],
    notices: [],
    loaded: false,
    loading: true,
    loadError: ''
  },

  onShow() {
    if (!auth.ensureAuth()) return Promise.resolve()
    return this.loadData()
  },

  async loadData() {
    const user = session.getUser() || {}
    const classroom = session.getCurrentClassroom()
    const studentId = Number(user.userId) || 0
    const name = user.nickName || user.userName || '同学'

    this.setData({
      displayName: name,
      avatarText: name.slice(0, 1),
      greeting: format.greetingText(),
      today: format.todayText(),
      classroom: classroom,
      loading: true,
      loadError: ''
    })

    const opts = { silent: true }
    const results = await Promise.all([
      format.settle(api.myCheckinStats(opts)),
      format.settle(api.unreadCount(opts)),
      format.settle(api.todoStats(opts)),
      format.settle(api.getActiveMood(classroom.id, opts)),
      format.settle(api.myGrades(opts)),
      format.settle(api.listHomeworks(classroom.id, opts)),
      studentId ? format.settle(api.myAnswers(studentId, opts)) : Promise.resolve({ ok: false }),
      format.settle(api.activeNotices('student', opts))
    ])

    const ck = dataOf(results[0], { total: 0, monthCount: 0, lastTime: null, lastClassroomName: '' }) || {}
    const unread = Number(dataOf(results[1], 0)) || 0
    const todo = dataOf(results[2], { total: 0, done: 0, undone: 0 }) || {}
    const moodData = dataOf(results[3], null)
    const grades = dataOf(results[4], []) || []
    const homeworks = dataOf(results[5], []) || []
    const answers = dataOf(results[6], null)
    const notices = (dataOf(results[7], []) || []).slice(0, 3)

    const pendingHomework = homeworks.filter(function (h) {
      if (h.status !== 1) return false
      return !h.submitted || !!(h.mine && h.mine.canResubmit)
    }).length
    const answerTotal = answers && Number(answers.total) ? Number(answers.total) : 0
    const answerRate = answerTotal > 0 ? answers.rate : null
    const unreadValue = unread > 99 ? 99 : unread

    const info = {
      pendingHomework: pendingHomework,
      gradesCount: grades.length,
      moodActive: !!moodData,
      unread: unreadValue,
      answerTotal: answerTotal,
      answerRate: answerRate
    }

    const allFailed = !results[0].ok && !results[1].ok && !results[2].ok && !results[3].ok && !results[4].ok && !results[5].ok

    this.setData({
      stats: {
        total: ck.total != null ? ck.total : 0,
        monthCount: ck.monthCount != null ? ck.monthCount : 0,
        lastTime: ck.lastTime || '',
        lastClassroomName: ck.lastClassroomName || ''
      },
      unread: unreadValue,
      todoUndone: todo.undone != null ? todo.undone : 0,
      pendingHomework: pendingHomework,
      answerTotal: answerTotal,
      answerRate: answerRate,
      modules: buildModules(info),
      notices: notices,
      loaded: true,
      loading: false,
      loadError: allFailed ? '学习数据加载失败，请检查网络或后端服务后下拉刷新重试' : ''
    })
  },

  goCheckin() {
    wx.switchTab({ url: '/pages/checkin/checkin' })
  },

  goMessages() {
    wx.navigateTo({ url: '/pages/messages/messages' })
  },

  goModule(e) {
    const key = e.currentTarget.dataset.key
    let target = null
    const modules = this.data.modules || []
    for (let i = 0; i < modules.length; i++) {
      if (modules[i].key === key) {
        target = modules[i]
        break
      }
    }
    if (!target) return
    if (target.tab) wx.switchTab({ url: target.url })
    else wx.navigateTo({ url: target.url })
  },

  openNotice(e) {
    const item = (this.data.notices || [])[Number(e.currentTarget.dataset.index) || 0]
    if (!item) return
    api.viewNotice(item.id, { silent: true }).catch(function () {})
    wx.showModal({
      title: item.title,
      content: item.content || '',
      showCancel: false,
      confirmText: '知道了'
    })
  },

  copyCode() {
    const code = this.data.classroom && this.data.classroom.code
    if (!code) {
      wx.showToast({ title: '当前课堂暂无口令记录，请到签到页输入口令', icon: 'none' })
      return
    }
    wx.setClipboardData({
      data: code,
      success() {
        wx.showToast({ title: '已复制课堂口令', icon: 'none' })
      }
    })
  },

  async onPullDownRefresh() {
    await this.loadData()
    wx.stopPullDownRefresh()
  }
})
