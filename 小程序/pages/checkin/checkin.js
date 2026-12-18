const session = require('../../utils/session')
const auth = require('../../utils/auth')
const api = require('../../utils/api')
const format = require('../../utils/format')

Page({
  data: {
    classroom: { id: 1, name: '软件工程', code: 'DEMO01' },
    codeInput: 'DEMO01',
    submittingMode: '',
    notice: { type: '', text: '' },
    lastSuccess: null,
    stats: { total: 0, monthCount: 0, lastTime: '', lastClassroomName: '' },
    statsLoading: true,
    statsError: '',
    history: [],
    historyLoading: true,
    historyError: ''
  },

  onLoad() {
    const classroom = session.getCurrentClassroom()
    this.setData({ classroom: classroom, codeInput: classroom.code || 'DEMO01' })
  },

  onShow() {
    if (!auth.ensureAuth()) return Promise.resolve()
    this.setData({ classroom: session.getCurrentClassroom() })
    return this.loadData()
  },

  async loadData() {
    this.setData({ statsLoading: true, historyLoading: true, statsError: '', historyError: '' })
    const opts = { silent: true }
    const results = await Promise.all([
      format.settle(api.myCheckinStats(opts)),
      format.settle(api.myCheckins(opts))
    ])
    const s = results[0]
    const h = results[1]
    const classroom = this.data.classroom || session.getCurrentClassroom()

    if (s.ok && s.data && s.data.data) {
      const d = s.data.data
      this.setData({
        stats: {
          total: d.total != null ? d.total : 0,
          monthCount: d.monthCount != null ? d.monthCount : 0,
          lastTime: d.lastTime || '',
          lastClassroomName: d.lastClassroomName || ''
        },
        statsLoading: false,
        statsError: ''
      })
    } else {
      this.setData({
        statsLoading: false,
        statsError: (s.error && s.error.message) || '签到统计加载失败，请重试'
      })
    }

    if (h.ok) {
      const rows = (h.data && h.data.data) || []
      const history = rows.map(function (item, index) {
        return {
          rowKey: String(item.classroomId) + '-' + String(item.createTime) + '-' + index,
          classroomId: item.classroomId,
          classroomName: item.classroomName || '',
          createTime: item.createTime || '',
          available: !!item.classroomName,
          isCurrent: Number(item.classroomId) === Number(classroom.id)
        }
      })
      this.setData({ history: history, historyLoading: false, historyError: '' })
    } else {
      this.setData({
        history: [],
        historyLoading: false,
        historyError: (h.error && h.error.message) || '签到记录加载失败，请重试'
      })
    }
  },

  async refreshData() {
    this.setData({ classroom: session.getCurrentClassroom(), notice: { type: '', text: '' }, lastSuccess: null })
    await this.loadData()
  },

  onPullDownRefresh() {
    this.setData({ classroom: session.getCurrentClassroom() })
    return this.loadData().then(function () {
      wx.stopPullDownRefresh()
    })
  },

  onCodeInput(e) {
    const normalized = String(e.detail.value || '').toUpperCase().replace(/[^A-Z0-9]/g, '').slice(0, 6)
    this.setData({ codeInput: normalized, notice: { type: '', text: '' } })
    return normalized
  },

  handleCheckin() {
    return this.doAction('signin')
  },

  handleJoin() {
    return this.doAction('join')
  },

  async doAction(mode) {
    if (this.data.submittingMode) return
    const code = String(this.data.codeInput || '').trim().toUpperCase()
    if (!/^[A-Z0-9]{6}$/.test(code)) {
      this.setData({ notice: { type: 'error', text: '请输入 6 位字母或数字组成的课堂口令' }, lastSuccess: null })
      return
    }
    this.setData({ submittingMode: mode, notice: { type: '', text: '' }, lastSuccess: null })
    try {
      const res = mode === 'signin' ? await api.checkin(code, { silent: true }) : await api.joinClassroom(code, { silent: true })
      const d = (res && res.data) || {}
      const cid = Number(d.classroomId || d.id) || 0
      if (!cid) {
        throw new Error(mode === 'signin' ? '签到成功但未返回课堂信息，请稍后重试' : '加入成功但未返回课堂信息，请稍后重试')
      }
      const cname = d.classroomName || ('课堂 #' + cid)
      const ccode = d.classroomCode || code
      session.setCurrentClassroom({ id: cid, name: cname, code: ccode })
      const classroom = session.getCurrentClassroom()

      if (mode === 'signin') {
        this.setData({
          classroom: classroom,
          codeInput: ccode,
          notice: { type: 'success', text: '签到成功：' + cname + '，已设为当前课堂' },
          lastSuccess: { mode: 'signin', name: cname, text: '可以继续答题啦' }
        })
        wx.showToast({ title: '签到成功', icon: 'success' })
      } else {
        this.setData({
          classroom: classroom,
          codeInput: ccode,
          notice: { type: 'success', text: '已加入课堂：' + cname + '（仅加入名单，未记录签到）' },
          lastSuccess: { mode: 'join', name: cname, text: '已设为当前课堂，如需签到请再点“签到”' }
        })
        wx.showToast({ title: '已加入课堂', icon: 'success' })
      }
      await this.loadData()
    } catch (e) {
      const message = (e && e.message) || '操作失败，请稍后重试'
      this.setData({ notice: { type: 'error', text: message } })
      wx.showToast({ title: message.slice(0, 40), icon: 'none', duration: 2300 })
    } finally {
      this.setData({ submittingMode: '' })
    }
  },

  useRecord(e) {
    const index = Number(e.currentTarget.dataset.index)
    const record = (this.data.history || [])[index]
    if (!record) return
    if (!record.available) {
      wx.showToast({ title: '该课堂已不可用', icon: 'none' })
      return
    }
    session.setCurrentClassroom({ id: record.classroomId, name: record.classroomName })
    this.setData({ classroom: session.getCurrentClassroom() })
    wx.navigateTo({ url: '/pages/answer/answer' })
  },

  goAnswer() {
    wx.navigateTo({ url: '/pages/answer/answer' })
  },

  copyCode() {
    const code = this.data.classroom && this.data.classroom.code
    if (!code) {
      wx.showToast({ title: '暂无课堂口令记录，请在下方输入口令', icon: 'none' })
      return
    }
    wx.setClipboardData({
      data: code,
      success() {
        wx.showToast({ title: '已复制课堂口令', icon: 'none' })
      }
    })
  }
})
