const session = require('../../utils/session')
const auth = require('../../utils/auth')
const api = require('../../utils/api')
const format = require('../../utils/format')

const LETTERS = ['A', 'B', 'C', 'D']

function fallbackLetters() {
  return LETTERS.map(function (v) { return { value: v, text: '' } })
}

Page({
  data: {
    classroom: { id: 1, name: '软件工程', code: 'DEMO01' },
    filter: 'current',
    items: [],
    choices: {},
    pendingCount: 0,
    loading: true,
    loaded: false,
    error: '',
    errorCode: 0,
    submittingId: 0
  },

  onShow() {
    if (!auth.ensureAuth()) return Promise.resolve()
    this.setData({ classroom: session.getCurrentClassroom() })
    return this.loadData()
  },

  async loadData() {
    const classroom = session.getCurrentClassroom()
    this.setData({ classroom: classroom, loading: true, error: '', errorCode: 0 })
    try {
      const cid = this.data.filter === 'current' ? classroom.id : undefined
      const res = await api.listHomeworks(cid, { silent: true })
      const raw = (res && res.data) || []
      const items = await this.enrich(raw)
      this.setData({
        items: items,
        loading: false,
        loaded: true,
        error: '',
        errorCode: 0,
        pendingCount: items.filter(function (it) { return it.canSubmit }).length
      })
    } catch (e) {
      this.setData({
        items: [],
        loading: false,
        loaded: true,
        error: (e && e.message) || '作业加载失败，请稍后重试',
        errorCode: (e && e.code) || 0,
        pendingCount: 0
      })
    }
  },

  /**
   * 学生端作业接口（新版）直接返回 exerciseId / questionTitle / options；
   * 这里做兼容增强：若作业行没有 options，则用同课堂题库按 exerciseId 或标题补齐；
   * 彻底取不到选项时，仍展示 A/B/C/D 并提示以课堂公布题目为准，避免页面报错。
   */
  async enrich(raw) {
    const list = Array.isArray(raw) ? raw : []
    const classroomIds = []
    list.forEach(function (it) {
      const id = Number(it.classroomId)
      if (id && classroomIds.indexOf(id) < 0) classroomIds.push(id)
    })
    const results = await Promise.all(classroomIds.map(function (id) {
      return format.settle(api.listExercises(id, { silent: true }))
    }))
    const exByClassroom = {}
    classroomIds.forEach(function (id, idx) {
      const r = results[idx]
      exByClassroom[id] = (r.ok && r.data && Array.isArray(r.data.data)) ? r.data.data : []
    })
    const choices = this.data.choices || {}

    return list.map(function (item) {
      const exs = exByClassroom[Number(item.classroomId)] || []
      let ex = null
      if (item.exerciseId) {
        for (let i = 0; i < exs.length; i++) {
          if (Number(exs[i].id) === Number(item.exerciseId)) { ex = exs[i]; break }
        }
      }
      if (!ex) {
        for (let i = 0; i < exs.length; i++) {
          if (exs[i].title === item.title) { ex = exs[i]; break }
        }
      }

      let optionsList = []
      if (item.options) optionsList = format.parseOptions(item.options)
      else if (ex && ex.options) optionsList = format.parseOptions(ex.options)
      const optionsKnown = optionsList.length > 0
      const displayOptions = optionsKnown ? optionsList : fallbackLetters()
      // 后端新版学生作业接口已返回 exerciseId / questionTitle / options；
      // 兼容老结构：没有 questionTitle 时用同课堂题库里匹配到的题干。
      const stemRaw = item.questionTitle || (ex && ex.title) || ''
      const questionStem = stemRaw && stemRaw !== item.title ? stemRaw : ''

      const m = item.mine || null
      const submitted = !!item.submitted
      const canResubmit = !!(m && m.canResubmit)
      const canSubmit = item.status === 1 && (!submitted || canResubmit)
      let stateText = '未提交'
      let stateTone = 'orange'
      if (submitted) {
        if (canResubmit) { stateText = '已打回'; stateTone = 'danger' }
        else if (Number(m && m.status) === 1) { stateText = '已批改'; stateTone = 'success' }
        else if (Number(m && m.status) === 0) { stateText = '待批改'; stateTone = 'warning' }
        else { stateText = '已提交'; stateTone = 'info' }
      } else if (item.status !== 1) {
        stateText = '已关闭'
        stateTone = 'muted'
      } else if (item.overdue) {
        stateText = '已截止'
        stateTone = 'danger'
      }

      const scoreNum = m && m.score !== null && m.score !== undefined ? m.score : null
      let choiceLabel = '—'
      if (m && m.chooseOption) {
        const val = String(m.chooseOption).toUpperCase()
        const hit = optionsList.filter(function (o) { return o.value === val })[0]
        choiceLabel = hit ? hit.value + '. ' + hit.text : val
      }

      return Object.assign({}, item, {
        displayOptions: displayOptions,
        optionsKnown: optionsKnown,
        questionStem: questionStem,
        submitted: submitted,
        canSubmit: canSubmit,
        canResubmit: canResubmit,
        stateText: stateText,
        stateTone: stateTone,
        mineLate: !!(m && Number(m.late) === 1),
        scoreNum: scoreNum,
        scoreText: scoreNum !== null ? String(scoreNum) : '—',
        myChoiceLabel: choiceLabel,
        myComment: m && m.comment ? String(m.comment) : '',
        selected: canSubmit ? (choices[String(item.id)] || '') : '',
        note: ''
      })
    })
  },

  switchFilter(e) {
    const filter = e.currentTarget.dataset.filter
    if (!filter || filter === this.data.filter || this.data.loading) return
    this.setData({ filter: filter, items: [], error: '', errorCode: 0 })
    return this.loadData()
  },

  showAll() {
    if (this.data.loading) return
    this.setData({ filter: 'all', items: [], error: '', errorCode: 0 })
    return this.loadData()
  },

  retry() {
    return this.loadData()
  },

  refresh() {
    if (this.data.loading) return
    return this.loadData()
  },

  chooseOption(e) {
    const hid = Number(e.currentTarget.dataset.hid)
    const value = String(e.currentTarget.dataset.value || '').toUpperCase()
    const items = this.data.items || []
    let idx = -1
    for (let i = 0; i < items.length; i++) {
      if (Number(items[i].id) === hid) { idx = i; break }
    }
    if (idx < 0) return
    const item = items[idx]
    if (!item.canSubmit) return
    if (String(item.selected) === value) return
    const choices = Object.assign({}, this.data.choices || {})
    choices[String(hid)] = value
    const patch = { choices: choices }
    patch['items[' + idx + '].selected'] = value
    patch['items[' + idx + '].note'] = ''
    this.setData(patch)
  },

  async submitHomework(e) {
    if (this.data.submittingId) return
    const hid = Number(e.currentTarget.dataset.hid)
    const items = this.data.items || []
    let idx = -1
    for (let i = 0; i < items.length; i++) {
      if (Number(items[i].id) === hid) { idx = i; break }
    }
    if (idx < 0) return
    const item = items[idx]
    if (!item.canSubmit) {
      wx.showToast({ title: '这份作业当前不可提交', icon: 'none' })
      return
    }
    const selected = (this.data.choices || {})[String(hid)] || item.selected || ''
    if (!selected) {
      wx.showToast({ title: '请先选择一个答案', icon: 'none' })
      return
    }
    const confirmed = await new Promise(function (resolve) {
      wx.showModal({
        title: '确认提交',
        content: '提交「' + item.title + '」的答案 ' + selected + ' 吗？提交后不可修改（老师打回后可重新提交）。',
        confirmText: '确认提交',
        confirmColor: '#FF7A45',
        success: function (r) { resolve(!!r.confirm) },
        fail: function () { resolve(false) }
      })
    })
    if (!confirmed) return

    this.setData({ submittingId: hid })
    try {
      const res = await api.submitHomework({ homeworkId: hid, chooseOption: selected }, { silent: true })
      const d = (res && res.data) || {}
      const choices = Object.assign({}, this.data.choices || {})
      delete choices[String(hid)]
      this.setData({ choices: choices })
      await this.loadData()
      const score = d.score !== null && d.score !== undefined ? d.score : '—'
      const full = d.fullScore !== null && d.fullScore !== undefined ? d.fullScore : item.fullScore
      wx.showModal({
        title: d.late ? '提交成功（迟交）' : '提交成功',
        content: '本次得分：' + score + ' / ' + full + ' 分。' + (d.late ? '已过截止时间，系统已记录迟交。' : '') + ' 可在作业卡片查看老师评语。',
        showCancel: false,
        confirmText: '知道了',
        confirmColor: '#FF7A45'
      })
    } catch (err) {
      const message = (err && err.message) || '提交失败，请稍后重试'
      const patch = { submittingId: 0 }
      patch['items[' + idx + '].note'] = message
      this.setData(patch)
      wx.showToast({ title: message.slice(0, 40), icon: 'none', duration: 2300 })
    } finally {
      this.setData({ submittingId: 0 })
    }
  },

  goCheckin() {
    wx.switchTab({ url: '/pages/checkin/checkin' })
  },

  async onPullDownRefresh() {
    await this.loadData()
    wx.stopPullDownRefresh()
  }
})
