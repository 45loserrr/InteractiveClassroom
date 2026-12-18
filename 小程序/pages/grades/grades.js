const auth = require('../../utils/auth')
const api = require('../../utils/api')
const format = require('../../utils/format')

function mapGrade(grade, index) {
  const detailsRaw = Array.isArray(grade.details) ? grade.details : null
  const details = (detailsRaw || []).map(function (d, di) {
    const score = d.score !== null && d.score !== undefined ? d.score : null
    const max = d.maxScore !== null && d.maxScore !== undefined ? d.maxScore : null
    return {
      rowKey: String(d.exerciseId != null ? d.exerciseId : 'd') + '-' + di,
      exerciseId: d.exerciseId,
      title: d.title || '题目',
      choice: d.choice || '',
      choiceLabel: d.choice ? String(d.choice).toUpperCase() : '未作答',
      scoreText: score === null ? '—' : (score + ' / ' + (max === null ? '—' : max)),
      correct: typeof d.correct === 'boolean' ? d.correct : null,
      duplicate: !!d.duplicate
    }
  })
  const hasScore = grade.score !== undefined && grade.score !== null
  const hasRank = grade.rank !== undefined && grade.rank !== null
  return {
    rowKey: (grade.classroomName || 'grade') + '-' + (grade.endTime || '') + '-' + index,
    classroomName: grade.classroomName || '课堂',
    endTime: grade.endTime || '',
    score: hasScore ? grade.score : null,
    maxScore: grade.maxScore !== undefined && grade.maxScore !== null ? grade.maxScore : null,
    rank: hasRank ? grade.rank : null,
    hasScore: hasScore,
    hasRank: hasRank,
    hasDetails: details.length > 0,
    details: details,
    detailHidden: details.length === 0 && (hasScore || hasRank),
    onlyDetail: !hasScore && !hasRank && details.length > 0
  }
}

Page({
  data: {
    items: [],
    loading: true,
    loaded: false,
    error: '',
    errorCode: 0,
    updatedAt: ''
  },

  onShow() {
    if (!auth.ensureAuth()) return Promise.resolve()
    return this.loadGrades()
  },

  async loadGrades() {
    this.setData({ loading: true, error: '', errorCode: 0 })
    try {
      const res = await api.myGrades({ silent: true })
      const raw = Array.isArray(res && res.data) ? res.data : []
      const items = raw.map(mapGrade)
      const now = new Date()
      this.setData({
        items: items,
        loading: false,
        loaded: true,
        error: '',
        errorCode: 0,
        updatedAt: format.pad2(now.getHours()) + ':' + format.pad2(now.getMinutes()) + ':' + format.pad2(now.getSeconds())
      })
    } catch (e) {
      this.setData({
        items: [],
        loading: false,
        loaded: true,
        error: (e && e.message) || '成绩加载失败，请稍后重试',
        errorCode: (e && e.code) || 0
      })
    }
  },

  async refresh() {
    if (this.data.loading) return
    await this.loadGrades()
    if (!this.data.error) {
      wx.showToast({ title: '已刷新', icon: 'none', duration: 1000 })
    }
  },

  retry() {
    return this.loadGrades()
  },

  async onPullDownRefresh() {
    await this.loadGrades()
    wx.stopPullDownRefresh()
  }
})
