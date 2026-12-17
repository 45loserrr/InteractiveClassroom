const config = require('../../utils/config')
const session = require('../../utils/session')
const auth = require('../../utils/auth')
const api = require('../../utils/api')
const format = require('../../utils/format')

function doneKey(batchId) {
  return 'mp_mood_done_' + batchId
}

function readDone(batchId) {
  try {
    return !!wx.getStorageSync(doneKey(batchId))
  } catch (e) {
    return false
  }
}

Page({
  data: {
    classroom: { id: 1, name: '软件工程', code: 'DEMO01' },
    loading: true,
    loaded: false,
    error: '',
    errorCode: 0,
    batch: null,
    submitted: false,
    selected: '',
    reason: '',
    reasonLen: 0,
    submitting: false,
    expired: false,
    countdownText: '',
    unlimited: false,
    formError: ''
  },

  onShow() {
    if (!auth.ensureAuth()) return Promise.resolve()
    this.setData({ classroom: session.getCurrentClassroom() })
    return this.loadActive()
  },

  onHide() {
    this.stopTimer()
  },

  onUnload() {
    this.stopTimer()
  },

  stopTimer() {
    if (this._timer) {
      clearInterval(this._timer)
      this._timer = null
    }
  },

  async loadActive() {
    this.stopTimer()
    const classroom = this.data.classroom || session.getCurrentClassroom()
    this.setData({ loading: true, error: '', errorCode: 0, formError: '' })
    try {
      const res = await api.getActiveMood(classroom.id, { silent: true })
      const d = res && res.data
      if (!d) {
        this.setData({
          loading: false, loaded: true, error: '', errorCode: 0,
          batch: null, submitted: false, selected: '', reason: '', reasonLen: 0,
          expired: false, countdownText: '', unlimited: false, submitting: false
        })
        return
      }
      const allowed = Array.isArray(d.emojis) ? d.emojis : []
      const known = allowed.filter(function (t) { return !!config.MOOD_MAP[t] })
      const types = known.length ? known : config.MOOD_ORDER
      const emojis = types.map(function (t) {
        return { type: t, emoji: config.MOOD_MAP[t].emoji, label: config.MOOD_MAP[t].label }
      })
      const parsed = d.endTime ? format.parseTime(d.endTime) : null
      const endAt = parsed ? parsed.getTime() : 0
      const prevId = this.data.batch ? Number(this.data.batch.batchId) : 0
      const sameBatch = prevId === Number(d.batchId)
      const done = sameBatch ? (this.data.submitted || readDone(d.batchId)) : readDone(d.batchId)
      const batch = {
        batchId: d.batchId,
        question: d.question || '你现在的心情怎么样？',
        emojis: emojis,
        endAt: endAt,
        endTime: d.endTime || ''
      }
      this.setData({
        batch: batch,
        loading: false,
        loaded: true,
        error: '',
        errorCode: 0,
        submitted: done,
        selected: sameBatch && !done ? this.data.selected : '',
        reason: sameBatch && !done ? this.data.reason : '',
        reasonLen: sameBatch && !done ? this.data.reasonLen : 0,
        expired: false,
        countdownText: endAt ? format.formatDuration(endAt - Date.now()) : '不限时',
        unlimited: !endAt,
        submitting: false,
        formError: ''
      })
      if (done) {
        this.stopTimer()
      } else {
        this.startTimer()
      }
    } catch (e) {
      this.setData({
        loading: false,
        loaded: true,
        error: (e && e.message) || '心情采集加载失败，请稍后重试',
        errorCode: (e && e.code) || 0
      })
    }
  },

  startTimer() {
    this.stopTimer()
    const batch = this.data.batch
    if (!batch || !batch.endAt) {
      this.setData({ countdownText: '不限时', unlimited: true, expired: false })
      return
    }
    const self = this
    const endAt = batch.endAt
    function tick() {
      const left = endAt - Date.now()
      if (left <= 0) {
        self.stopTimer()
        self.setData({ expired: true, countdownText: '已结束', unlimited: false })
        return
      }
      self.setData({ countdownText: format.formatDuration(left), expired: false, unlimited: false })
    }
    tick()
    this._timer = setInterval(tick, 1000)
  },

  selectMood(e) {
    if (this.data.submitted || this.data.expired) return
    const type = e.currentTarget.dataset.type
    if (!type) return
    this.setData({ selected: type, formError: '' })
  },

  onReasonInput(e) {
    const value = String(e.detail.value || '').slice(0, 200)
    this.setData({ reason: value, reasonLen: value.length, formError: '' })
    return value
  },

  async submitMood() {
    if (this.data.submitting) return
    const batch = this.data.batch
    if (!batch) return
    if (this.data.expired) {
      wx.showToast({ title: '本次心情采集已结束', icon: 'none' })
      return
    }
    if (!this.data.selected) {
      this.setData({ formError: '请先选一个最接近你此刻心情的表情' })
      wx.showToast({ title: '请先选一个表情', icon: 'none' })
      return
    }
    const reason = String(this.data.reason || '').trim()
    if (reason.length > 200) {
      this.setData({ formError: '想说的话最多 200 个字' })
      return
    }
    this.setData({ submitting: true, formError: '' })
    try {
      await api.submitMood({ batchId: batch.batchId, moodType: this.data.selected, reason: reason }, { silent: true })
      try {
        wx.setStorageSync(doneKey(batch.batchId), { moodType: this.data.selected, at: Date.now() })
      } catch (e) {
        // 本地记录失败不影响已提交结果
      }
      this.stopTimer()
      this.setData({ submitting: false, submitted: true, formError: '' })
      wx.showToast({ title: '提交成功，谢谢反馈', icon: 'success' })
    } catch (e) {
      const message = (e && e.message) || '提交失败，请稍后重试'
      this.setData({ submitting: false, formError: message })
      wx.showToast({ title: message.slice(0, 40), icon: 'none', duration: 2300 })
      if (/超时|结束|过期|时间已到/.test(message)) {
        this.stopTimer()
        this.setData({ expired: true, countdownText: '已结束' })
      }
    }
  },

  async submitAgain() {
    if (this.data.submitting) return
    const batch = this.data.batch
    if (!batch) return
    try {
      wx.removeStorageSync(doneKey(batch.batchId))
    } catch (e) {
      // ignore
    }
    this.setData({ submitted: false, selected: '', reason: '', reasonLen: 0, formError: '' })
    return this.loadActive()
  },

  retry() {
    return this.loadActive()
  },

  async onPullDownRefresh() {
    await this.loadActive()
    wx.stopPullDownRefresh()
  }
})
