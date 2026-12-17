const session = require('../../utils/session')
const auth = require('../../utils/auth')
const api = require('../../utils/api')
const format = require('../../utils/format')

function mapExercise(q) {
  return {
    id: q.id,
    title: q.title || '',
    optionsList: format.parseOptions(q.options),
    diffLabel: format.difficultyLabel(q.difficulty),
    selected: '',
    result: null,
    locked: false,
    note: ''
  }
}

function mapRecord(r, index) {
  return {
    rowKey: String(r.exerciseId) + '-' + index,
    exerciseId: r.exerciseId,
    title: r.title || '',
    optionsList: format.parseOptions(r.options),
    chooseOption: String(r.chooseOption || '').toUpperCase(),
    chooseLabel: format.optionLabel(r.options, r.chooseOption),
    rightAnswer: String(r.rightAnswer || '').toUpperCase(),
    rightLabel: format.optionLabel(r.options, r.rightAnswer),
    correct: !!r.correct
  }
}

function mapWrong(r, index) {
  return {
    rowKey: 'w-' + String(r.exerciseId) + '-' + index,
    exerciseId: r.exerciseId,
    title: r.title || '',
    optionsList: format.parseOptions(r.options),
    chooseOption: String(r.chooseOption || '').toUpperCase(),
    chooseLabel: format.optionLabel(r.options, r.chooseOption),
    rightAnswer: String(r.rightAnswer || '').toUpperCase(),
    rightLabel: format.optionLabel(r.options, r.rightAnswer)
  }
}

function labelOf(question, value) {
  const v = String(value || '').toUpperCase()
  const list = (question && question.optionsList) || []
  for (let i = 0; i < list.length; i++) {
    if (list[i].value === v) return v + '. ' + list[i].text
  }
  return v || '—'
}

Page({
  data: {
    studentId: 0,
    classroom: { id: 1, name: '软件工程', code: 'DEMO01' },
    activeTab: 'answer',
    exercises: [],
    exercisesLoading: true,
    exercisesError: '',
    records: [],
    recordSummary: { total: 0, correctCount: 0, rate: 0 },
    recordLoading: true,
    recordError: '',
    wrong: [],
    wrongLoading: true,
    wrongError: '',
    submittingId: 0,
    loaded: false
  },

  onShow() {
    if (!auth.ensureAuth()) return Promise.resolve()
    const user = session.getUser() || {}
    this.setData({
      studentId: Number(user.userId) || 0,
      classroom: session.getCurrentClassroom()
    })
    return this.loadAll()
  },

  async loadAll() {
    await Promise.all([this.loadExercises(), this.loadRecords(), this.loadWrong()])
    this.setData({ loaded: true })
  },

  async loadExercises() {
    this.setData({ exercisesLoading: true, exercisesError: '' })
    try {
      const res = await api.listExercises(this.data.classroom.id, { silent: true })
      const raw = Array.isArray(res && res.data) ? res.data : []
      this.setData({
        exercises: raw.map(mapExercise),
        exercisesLoading: false,
        exercisesError: ''
      })
    } catch (e) {
      this.setData({
        exercises: [],
        exercisesLoading: false,
        exercisesError: (e && e.message) || '题目加载失败，请稍后重试'
      })
    }
  },

  async loadRecords() {
    this.setData({ recordLoading: true, recordError: '' })
    const studentId = this.data.studentId
    if (!studentId) {
      this.setData({ recordLoading: false, recordError: '未获取到学生身份，请退出后重新登录' })
      return
    }
    try {
      const res = await api.myAnswers(studentId, { silent: true })
      const d = (res && res.data) || {}
      const list = Array.isArray(d.list) ? d.list : []
      this.setData({
        records: list.map(mapRecord),
        recordSummary: {
          total: d.total != null ? d.total : list.length,
          correctCount: d.correctCount != null ? d.correctCount : 0,
          rate: d.rate != null ? Number(d.rate) : 0
        },
        recordLoading: false,
        recordError: ''
      })
    } catch (e) {
      this.setData({
        records: [],
        recordLoading: false,
        recordError: (e && e.message) || '答题记录加载失败，请稍后重试'
      })
    }
  },

  async loadWrong() {
    this.setData({ wrongLoading: true, wrongError: '' })
    const studentId = this.data.studentId
    if (!studentId) {
      this.setData({ wrongLoading: false, wrongError: '未获取到学生身份，请退出后重新登录' })
      return
    }
    try {
      const res = await api.wrongAnswers(studentId, this.data.classroom.id, { silent: true })
      const list = Array.isArray(res && res.data) ? res.data : []
      this.setData({ wrong: list.map(mapWrong), wrongLoading: false, wrongError: '' })
    } catch (e) {
      this.setData({
        wrong: [],
        wrongLoading: false,
        wrongError: (e && e.message) || '错题本加载失败，请稍后重试'
      })
    }
  },

  switchTab(e) {
    const tab = e.currentTarget.dataset.tab
    if (!tab || tab === this.data.activeTab) return
    this.setData({ activeTab: tab })
    if (tab === 'record' && this.data.recordError) this.loadRecords()
    if (tab === 'wrong' && this.data.wrongError) this.loadWrong()
    if (tab === 'answer' && this.data.exercisesError) this.loadExercises()
  },

  chooseOption(e) {
    const qid = Number(e.currentTarget.dataset.qid)
    const value = String(e.currentTarget.dataset.value || '').toUpperCase()
    const list = this.data.exercises || []
    let idx = -1
    for (let i = 0; i < list.length; i++) {
      if (Number(list[i].id) === qid) { idx = i; break }
    }
    if (idx < 0) return
    const q = list[idx]
    if (q.result || q.locked) return
    if (q.selected === value) return
    const patch = {}
    patch['exercises[' + idx + '].selected'] = value
    patch['exercises[' + idx + '].note'] = ''
    this.setData(patch)
  },

  async submitAnswer(e) {
    if (this.data.submittingId) return
    const qid = Number(e.currentTarget.dataset.qid)
    const list = this.data.exercises || []
    let idx = -1
    for (let i = 0; i < list.length; i++) {
      if (Number(list[i].id) === qid) { idx = i; break }
    }
    if (idx < 0) return
    const q = list[idx]
    if (q.result || q.locked) return
    if (!q.selected) {
      wx.showToast({ title: '请先选择一个答案', icon: 'none' })
      return
    }
    if (!this.data.studentId) {
      wx.showToast({ title: '未获取到学生身份，请重新登录', icon: 'none' })
      return
    }
    this.setData({ submittingId: qid })
    try {
      const res = await api.submitAnswer({
        exerciseId: qid,
        studentId: this.data.studentId,
        chooseOption: q.selected
      }, { silent: true })
      const d = (res && res.data) || {}
      const result = {
        correct: !!d.correct,
        rightAnswer: String(d.rightAnswer || '').toUpperCase(),
        rightLabel: labelOf(q, d.rightAnswer),
        chooseOption: q.selected,
        chooseLabel: labelOf(q, q.selected),
        analysis: d.analysis || ''
      }
      const patch = { submittingId: 0 }
      patch['exercises[' + idx + '].result'] = result
      patch['exercises[' + idx + '].note'] = ''
      this.setData(patch)
      wx.showToast({
        title: result.correct ? '回答正确' : '回答错误，正确答案 ' + result.rightAnswer,
        icon: result.correct ? 'success' : 'none',
        duration: 1800
      })
      // 后台刷新记录与错题本，让页签数量和内容保持最新
      this.loadRecords()
      this.loadWrong()
    } catch (err) {
      const message = (err && err.message) || '提交失败，请稍后重试'
      const patch = { submittingId: 0 }
      patch['exercises[' + idx + '].note'] = message
      if (/已经答过|已经答|答过这题/.test(message)) patch['exercises[' + idx + '].locked'] = true
      this.setData(patch)
      wx.showToast({ title: message.slice(0, 40), icon: 'none', duration: 2300 })
    } finally {
      this.setData({ submittingId: 0 })
    }
  },

  retryExercises() {
    return this.loadExercises()
  },

  retryRecords() {
    return this.loadRecords()
  },

  retryWrong() {
    return this.loadWrong()
  },

  async refreshAll() {
    if (this.data.exercisesLoading || this.data.recordLoading || this.data.wrongLoading) return
    await this.loadAll()
    if (!this.data.exercisesError && !this.data.recordError && !this.data.wrongError) {
      wx.showToast({ title: '已刷新', icon: 'none', duration: 1000 })
    }
  },

  goCheckin() {
    wx.switchTab({ url: '/pages/checkin/checkin' })
  },

  async onPullDownRefresh() {
    await this.loadAll()
    wx.stopPullDownRefresh()
  }
})
