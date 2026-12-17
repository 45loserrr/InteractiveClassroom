const session = require('../../utils/session')
const auth = require('../../utils/auth')
const api = require('../../utils/api')
const format = require('../../utils/format')

function storageKey(studentId, practiceId) {
  return 'mp_practice_' + studentId + '_' + practiceId
}

function readSaved(studentId, practiceId) {
  try {
    const value = wx.getStorageSync(storageKey(studentId, practiceId))
    return Array.isArray(value) ? value : []
  } catch (e) {
    return []
  }
}

function buildPractice(p, names, classroom, doneCount) {
  const status = Number(p.status)
  const cid = Number(p.classroomId)
  const isCurrent = cid === Number(classroom.id)
  let statusText = '已结束'
  let statusTone = 'info'
  if (status === 1) { statusText = '进行中'; statusTone = 'success' }
  else if (status === 3) { statusText = '已归档'; statusTone = 'muted' }
  return {
    id: p.id,
    name: p.name || ('练习 #' + p.id),
    classroomId: cid,
    classroomLabel: isCurrent ? classroom.name : (names[cid] || ('课堂 #' + cid)),
    isCurrent: isCurrent,
    status: status,
    statusText: statusText,
    statusTone: statusTone,
    startText: p.startTime ? format.shortTime(p.startTime) : '',
    doneCount: doneCount || 0
  }
}

function practiceRank(p) {
  return (p.status === 1 ? 0 : 2) + (p.isCurrent ? 0 : 1)
}

Page({
  data: {
    studentId: 0,
    classroom: { id: 1, name: '软件工程', code: 'DEMO01' },
    practices: [],
    practicesLoading: true,
    practicesError: '',
    selectedId: 0,
    selectedPractice: null,
    detailLoading: false,
    detailError: '',
    questions: [],
    progress: { answered: 0, total: 0, correct: 0, rate: 0, percent: 0 },
    wrongList: [],
    statsVisible: false,
    statsLoading: false,
    statsError: '',
    stats: null,
    submittingId: 0
  },

  onShow() {
    if (!auth.ensureAuth()) return Promise.resolve()
    const user = session.getUser() || {}
    this.setData({
      studentId: Number(user.userId) || 0,
      classroom: session.getCurrentClassroom()
    })
    return this.loadPractices()
  },

  async loadPractices() {
    const reopenStats = this.data.statsVisible
    this.setData({ practicesLoading: true, practicesError: '' })
    try {
      const results = await Promise.all([
        format.settle(api.listPractices({ silent: true })),
        format.settle(api.myCheckins({ silent: true }))
      ])
      if (!results[0].ok) throw (results[0].error || new Error('练习列表加载失败'))
      const raw = (results[0].data && Array.isArray(results[0].data.data)) ? results[0].data.data : []
      const names = {}
      if (results[1].ok && results[1].data && Array.isArray(results[1].data.data)) {
        results[1].data.data.forEach(function (r) {
          if (r.classroomId && r.classroomName) names[Number(r.classroomId)] = r.classroomName
        })
      }
      this._classroomNames = names
      const classroom = this.data.classroom || session.getCurrentClassroom()
      const studentId = this.data.studentId
      const list = raw.map(function (p) {
        return buildPractice(p, names, classroom, readSaved(studentId, p.id).length)
      }).sort(function (a, b) {
        return practiceRank(a) - practiceRank(b) || Number(b.id) - Number(a.id)
      })

      let selectedId = 0
      if (this.data.selectedId) {
        for (let i = 0; i < list.length; i++) {
          if (Number(list[i].id) === Number(this.data.selectedId)) { selectedId = this.data.selectedId; break }
        }
      }
      if (!selectedId && list.length) {
        const currentActive = list.filter(function (p) { return p.isCurrent && p.status === 1 })[0]
        const active = list.filter(function (p) { return p.status === 1 })[0]
        selectedId = (currentActive || active || list[0]).id
      }

      this.setData({ practices: list, practicesLoading: false, practicesError: '' })
      if (selectedId) {
        await this.loadDetail(selectedId)
        if (reopenStats) await this.loadStats()
      } else {
        this.setData({
          selectedId: 0, selectedPractice: null, questions: [], detailError: '', detailLoading: false,
          progress: { answered: 0, total: 0, correct: 0, rate: 0, percent: 0 }, wrongList: [],
          statsVisible: false, stats: null, statsError: '', statsLoading: false
        })
      }
    } catch (e) {
      this.setData({
        practicesLoading: false,
        practicesError: (e && e.message) || '练习列表加载失败，请稍后重试'
      })
    }
  },

  async selectPractice(e) {
    const id = Number(e.currentTarget.dataset.id)
    if (!id || this.data.detailLoading) return
    if (Number(this.data.selectedId) === id && this.data.questions.length && !this.data.detailError) return
    await this.loadDetail(id)
  },

  async loadDetail(id) {
    const pid = Number(id)
    if (!pid) return
    this.setData({
      selectedId: pid,
      detailLoading: true,
      detailError: '',
      questions: [],
      wrongList: [],
      progress: { answered: 0, total: 0, correct: 0, rate: 0, percent: 0 },
      statsVisible: false,
      stats: null,
      statsError: '',
      statsLoading: false
    })
    try {
      const res = await api.getPractice(pid, { silent: true })
      const d = (res && res.data) || {}
      const practice = d.practice || null
      const rawQs = Array.isArray(d.questions) ? d.questions : []
      const saved = readSaved(this.data.studentId, pid)
      const savedMap = {}
      saved.forEach(function (item) {
        if (item && item.exerciseId != null) savedMap[Number(item.exerciseId)] = item
      })

      const questions = rawQs.map(function (q) {
        const savedItem = savedMap[Number(q.exerciseId)]
        let result = null
        if (savedItem) {
          result = {
            correct: !!savedItem.correct,
            rightAnswer: String(savedItem.rightAnswer || '').toUpperCase(),
            analysis: savedItem.analysis || '',
            chooseOption: String(savedItem.chooseOption || '').toUpperCase()
          }
        }
        return {
          exerciseId: q.exerciseId,
          title: q.title || '',
          optionsList: format.parseOptions(q.options),
          selected: result ? result.chooseOption : '',
          result: result,
          locked: false,
          note: ''
        }
      })

      let selectedPractice = null
      const list = this.data.practices || []
      for (let i = 0; i < list.length; i++) {
        if (Number(list[i].id) === pid) { selectedPractice = list[i]; break }
      }
      if (!selectedPractice && practice) {
        selectedPractice = buildPractice(practice, this._classroomNames || {}, this.data.classroom || session.getCurrentClassroom(), saved.length)
      }
      this.setData({
        selectedPractice: selectedPractice,
        questions: questions,
        detailLoading: false,
        detailError: ''
      })
      this.updateProgress()
      this.updatePracticeDone(pid)
    } catch (e) {
      this.setData({
        questions: [],
        wrongList: [],
        progress: { answered: 0, total: 0, correct: 0, rate: 0, percent: 0 },
        detailLoading: false,
        detailError: (e && e.message) || '练习题目加载失败，请稍后重试'
      })
    }
  },

  updatePracticeDone(pid) {
    const list = this.data.practices || []
    let idx = -1
    for (let i = 0; i < list.length; i++) {
      if (Number(list[i].id) === Number(pid)) { idx = i; break }
    }
    if (idx < 0) return
    const answered = (this.data.questions || []).filter(function (q) { return !!q.result }).length
    if (Number(list[idx].doneCount) === answered) return
    const patch = {}
    patch['practices[' + idx + '].doneCount'] = answered
    this.setData(patch)
  },

  updateProgress() {
    const qs = this.data.questions || []
    const answered = qs.filter(function (q) { return !!q.result }).length
    const correct = qs.filter(function (q) { return !!(q.result && q.result.correct) }).length
    const wrongList = qs.filter(function (q) { return !!(q.result && !q.result.correct) }).map(function (q) {
      const r = q.result
      let chooseLabel = r.chooseOption
      let rightLabel = r.rightAnswer
      const opts = q.optionsList || []
      for (let i = 0; i < opts.length; i++) {
        if (opts[i].value === r.chooseOption) chooseLabel = opts[i].value + '. ' + opts[i].text
        if (opts[i].value === r.rightAnswer) rightLabel = opts[i].value + '. ' + opts[i].text
      }
      return {
        rowKey: 'w-' + q.exerciseId,
        title: q.title,
        chooseLabel: chooseLabel || '—',
        rightLabel: rightLabel || '—',
        analysis: r.analysis || ''
      }
    })
    this.setData({
      progress: {
        answered: answered,
        total: qs.length,
        correct: correct,
        rate: answered ? Math.round(correct * 100 / answered) : 0,
        percent: qs.length ? Math.round(answered * 100 / qs.length) : 0
      },
      wrongList: wrongList
    })
    this.updatePracticeDone(this.data.selectedId)
  },

  persistResults() {
    if (!this.data.selectedId) return
    const saved = (this.data.questions || []).filter(function (q) { return !!q.result }).map(function (q) {
      return {
        exerciseId: q.exerciseId,
        chooseOption: q.result.chooseOption,
        correct: q.result.correct,
        rightAnswer: q.result.rightAnswer,
        analysis: q.result.analysis || ''
      }
    })
    try {
      wx.setStorageSync(storageKey(this.data.studentId, this.data.selectedId), saved)
    } catch (e) {
      // 本地缓存失败不影响本次作答展示
    }
  },

  chooseOption(e) {
    const eid = Number(e.currentTarget.dataset.eid)
    const value = String(e.currentTarget.dataset.value || '').toUpperCase()
    const qs = this.data.questions || []
    let idx = -1
    for (let i = 0; i < qs.length; i++) {
      if (Number(qs[i].exerciseId) === eid) { idx = i; break }
    }
    if (idx < 0) return
    const q = qs[idx]
    if (q.result || q.locked) return
    if (q.selected === value) return
    const patch = {}
    patch['questions[' + idx + '].selected'] = value
    patch['questions[' + idx + '].note'] = ''
    this.setData(patch)
  },

  async submitPractice(e) {
    if (this.data.submittingId) return
    const eid = Number(e.currentTarget.dataset.eid)
    const qs = this.data.questions || []
    let idx = -1
    for (let i = 0; i < qs.length; i++) {
      if (Number(qs[i].exerciseId) === eid) { idx = i; break }
    }
    if (idx < 0) return
    const q = qs[idx]
    if (q.result || q.locked) return
    if (!q.selected) {
      wx.showToast({ title: '请先选择一个答案', icon: 'none' })
      return
    }
    if (!this.data.studentId) {
      wx.showToast({ title: '未获取到学生身份，请重新登录', icon: 'none' })
      return
    }
    this.setData({ submittingId: eid })
    try {
      const res = await api.answerPractice(this.data.selectedId, {
        exerciseId: eid,
        studentId: this.data.studentId,
        chooseOption: q.selected
      }, { silent: true })
      const d = (res && res.data) || {}
      const result = {
        correct: !!d.correct,
        rightAnswer: String(d.rightAnswer || '').toUpperCase(),
        analysis: d.analysis || '',
        chooseOption: q.selected
      }
      const patch = { submittingId: 0 }
      patch['questions[' + idx + '].result'] = result
      patch['questions[' + idx + '].note'] = ''
      this.setData(patch)
      this.persistResults()
      this.updateProgress()
      wx.showToast({
        title: result.correct ? '回答正确' : '回答错误，正确答案 ' + result.rightAnswer,
        icon: result.correct ? 'success' : 'none',
        duration: 1800
      })
    } catch (err) {
      const message = (err && err.message) || '提交失败，请稍后重试'
      const patch = { submittingId: 0 }
      patch['questions[' + idx + '].note'] = message
      if (/已经练过|已经练|练过这/.test(message)) patch['questions[' + idx + '].locked'] = true
      this.setData(patch)
      wx.showToast({ title: message.slice(0, 40), icon: 'none', duration: 2300 })
    } finally {
      this.setData({ submittingId: 0 })
    }
  },

  async toggleStats() {
    if (this.data.statsVisible) {
      this.setData({ statsVisible: false })
      return
    }
    if (this.data.stats && !this.data.statsError) {
      this.setData({ statsVisible: true })
      return
    }
    await this.loadStats()
  },

  async loadStats() {
    if (!this.data.selectedId) return
    const pid = this.data.selectedId
    this.setData({ statsVisible: true, statsLoading: true, statsError: '' })
    try {
      const res = await api.getPracticeStats(pid, { silent: true })
      const d = (res && res.data) || {}
      const weakRaw = Array.isArray(d.weak) ? d.weak : []
      const weak = weakRaw.slice(0, 5).map(function (w, i) {
        return {
          rowKey: 'weak-' + i,
          title: w.title || '题目',
          rate: w.rate != null ? Number(w.rate) : 0
        }
      })
      this.setData({
        stats: {
          personCount: d.personCount != null ? Number(d.personCount) : 0,
          answerCount: d.answerCount != null ? Number(d.answerCount) : 0,
          correctRate: d.correctRate != null ? Number(d.correctRate) : 0,
          weak: weak
        },
        statsLoading: false,
        statsError: ''
      })
    } catch (e) {
      this.setData({
        stats: null,
        statsLoading: false,
        statsError: (e && e.message) || '练习统计加载失败，请稍后重试'
      })
    }
  },

  retryStats() {
    return this.loadStats()
  },

  retryPractices() {
    return this.loadPractices()
  },

  retryDetail() {
    return this.loadDetail(this.data.selectedId)
  },

  async refreshAll() {
    if (this.data.practicesLoading) return
    await this.loadPractices()
    if (!this.data.practicesError && !this.data.detailError) {
      wx.showToast({ title: '已刷新', icon: 'none', duration: 1000 })
    }
  },

  goCheckin() {
    wx.switchTab({ url: '/pages/checkin/checkin' })
  },

  async onPullDownRefresh() {
    await this.loadPractices()
    wx.stopPullDownRefresh()
  }
})
