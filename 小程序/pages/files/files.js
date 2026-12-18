const session = require('../../utils/session')
const auth = require('../../utils/auth')
const api = require('../../utils/api')
const format = require('../../utils/format')
const download = require('../../utils/download')

const PAGE_SIZE = 10
const SORT_OPTIONS = [
  { label: '最近上传', value: 'time' },
  { label: '文件大小', value: 'size' },
  { label: '下载次数', value: 'downloads' },
  { label: '文件名', value: 'name' }
]

function mapFile(f) {
  if (!f) return null
  return Object.assign({}, f, {
    rowKey: String(f.id),
    sizeLabel: format.formatSize(f.size),
    typeLabel: format.typeLabel(f.type, f.name),
    icon: format.fileIcon(f.type, f.name),
    timeText: f.createTime || '—',
    uploaderText: f.uploader || '老师',
    visibilityText: f.visibility === 'classroom' ? '课堂成员可见' : '仅自己可见'
  })
}

function buildTypeOptions(fullSummary, rows, currentType) {
  const seen = {}
  if (fullSummary && fullSummary.bytesByType) {
    Object.keys(fullSummary.bytesByType).forEach(function (k) { seen[k] = true })
  }
  ;(rows || []).forEach(function (r) { if (r.type) seen[r.type] = true })
  if (currentType) seen[currentType] = true
  const options = [{ value: '', label: '全部类型' }]
  Object.keys(seen).forEach(function (mime) {
    options.push({ value: mime, label: format.typeLabel(mime, '') })
  })
  return options
}

Page({
  data: {
    classroom: { id: 1, name: '软件工程', code: 'DEMO01' },
    nameInput: '',
    filters: { name: '', type: '', sortBy: 'time' },
    sortOptions: SORT_OPTIONS,
    sortLabels: SORT_OPTIONS.map(function (s) { return s.label }),
    sortIndex: 0,
    sortLabel: SORT_OPTIONS[0].label,
    typeOptions: [{ value: '', label: '全部类型' }],
    rows: [],
    total: 0,
    page: 1,
    hasMore: false,
    loading: true,
    loadingMore: false,
    loaded: false,
    error: '',
    errorCode: 0,
    summary: { count: 0, bytes: 0, downloads: 0 },
    summarySize: '0 B',
    detailVisible: false,
    detailId: 0,
    detailLoading: false,
    detailError: '',
    detail: null
  },

  onShow() {
    if (!auth.ensureAuth()) return Promise.resolve()
    this.setData({ classroom: session.getCurrentClassroom() })
    return this.loadPage(true)
  },

  async loadPage(reset) {
    const classroom = this.data.classroom || session.getCurrentClassroom()
    const filters = this.data.filters || { name: '', type: '', sortBy: 'time' }
    if (!reset && (this.data.loadingMore || this.data.loading || !this.data.hasMore)) return
    const targetPage = reset ? 1 : (Number(this.data.page) + 1)
    if (reset) this.setData({ loading: true, error: '', errorCode: 0, loadingMore: false })
    else this.setData({ loadingMore: true })

    const base = { classroomId: classroom.id, sortBy: filters.sortBy }
    if (filters.name) base.name = filters.name
    if (filters.type) base.type = filters.type
    const listParams = Object.assign({}, base, { page: targetPage, pageSize: PAGE_SIZE })

    const results = await Promise.all([
      format.settle(api.listFiles(listParams, { silent: true })),
      format.settle(api.fileSummary(base, { silent: true })),
      reset ? format.settle(api.fileSummary({ classroomId: classroom.id }, { silent: true })) : Promise.resolve({ ok: false })
    ])
    const listRes = results[0]
    const sumRes = results[1]
    const fullRes = results[2]

    if (!listRes.ok) {
      const message = (listRes.error && listRes.error.message) || '文件列表加载失败，请稍后重试'
      const code = (listRes.error && listRes.error.code) || 0
      if (reset) {
        this.setData({ rows: [], total: 0, hasMore: false, loading: false, loaded: true, error: message, errorCode: code, summary: { count: 0, bytes: 0, downloads: 0 }, summarySize: '0 B' })
      } else {
        this.setData({ loadingMore: false })
        wx.showToast({ title: message.slice(0, 40), icon: 'none' })
      }
      return
    }

    const d = (listRes.data && listRes.data.data) || {}
    const newRows = (Array.isArray(d.rows) ? d.rows : []).map(mapFile)
    const total = Number(d.total) || 0
    const rows = reset ? newRows : (this.data.rows || []).concat(newRows)
    let summary = this.data.summary
    let summarySize = this.data.summarySize
    if (sumRes.ok && sumRes.data && sumRes.data.data) {
      const s = sumRes.data.data
      summary = { count: Number(s.count) || 0, bytes: Number(s.bytes) || 0, downloads: Number(s.downloads) || 0 }
      summarySize = format.formatSize(summary.bytes)
    }
    let typeOptions = this.data.typeOptions
    if (reset) {
      const fullSummary = fullRes.ok && fullRes.data && fullRes.data.data ? fullRes.data.data : null
      typeOptions = buildTypeOptions(fullSummary, newRows, filters.type)
    }
    this.setData({
      rows: rows,
      total: total,
      page: Number(d.page) || targetPage,
      hasMore: rows.length < total,
      loading: false,
      loadingMore: false,
      loaded: true,
      error: '',
      errorCode: 0,
      summary: summary,
      summarySize: summarySize,
      typeOptions: typeOptions
    })
  },

  reload() {
    if (this.data.loading) return Promise.resolve()
    return this.loadPage(true)
  },

  retry() {
    return this.loadPage(true)
  },

  loadMore() {
    if (this.data.loading || this.data.loadingMore || !this.data.hasMore) return Promise.resolve()
    return this.loadPage(false)
  },

  onReachBottom() {
    return this.loadMore()
  },

  onSearchInput(e) {
    const value = String(e.detail.value || '')
    this.setData({ nameInput: value })
    if (!value.trim() && this.data.filters.name) {
      this.setData({ 'filters.name': '' })
      return this.loadPage(true)
    }
  },

  applySearch() {
    const name = String(this.data.nameInput || '').trim()
    if (name === this.data.filters.name) {
      if (this.data.loading) return Promise.resolve()
    }
    this.setData({ 'filters.name': name })
    return this.loadPage(true)
  },

  clearSearch() {
    this.setData({ nameInput: '' })
    if (this.data.filters.name) {
      this.setData({ 'filters.name': '' })
      return this.loadPage(true)
    }
    return Promise.resolve()
  },

  selectType(e) {
    let value = String(e.currentTarget.dataset.value || '')
    if (value === this.data.filters.type) {
      if (!value) return
      value = ''
    }
    this.setData({ 'filters.type': value })
    return this.loadPage(true)
  },

  onSortChange(e) {
    const idx = Number(e.detail.value)
    const option = SORT_OPTIONS[idx]
    if (!option || option.value === this.data.filters.sortBy) return
    this.setData({
      sortIndex: idx,
      sortLabel: option.label,
      'filters.sortBy': option.value
    })
    return this.loadPage(true)
  },

  resetFilters() {
    this.setData({
      nameInput: '',
      filters: { name: '', type: '', sortBy: 'time' },
      sortIndex: 0,
      sortLabel: SORT_OPTIONS[0].label
    })
    return this.loadPage(true)
  },

  downloadRow(e) {
    const id = Number(e.currentTarget.dataset.id)
    const row = (this.data.rows || []).filter(function (r) { return Number(r.id) === id })[0]
    if (!row) return
    download.downloadAndOpen(row)
  },

  openDetail(e) {
    const id = Number(e.currentTarget.dataset.id)
    if (!id) return
    this.setData({ detailVisible: true, detailId: id, detail: null, detailError: '', detailLoading: true })
    return this.loadDetail(id)
  },

  async loadDetail(id) {
    this.setData({ detailLoading: true, detailError: '' })
    try {
      const res = await api.getFile(id, { silent: true })
      const d = (res && res.data) || {}
      const file = mapFile(d.file || null)
      if (!file) throw new Error('文件不存在或已不可见')
      this.setData({
        detail: { file: file, references: Array.isArray(d.references) ? d.references : [] },
        detailLoading: false,
        detailError: ''
      })
    } catch (e) {
      this.setData({
        detail: null,
        detailLoading: false,
        detailError: (e && e.message) || '文件详情加载失败，请稍后重试'
      })
    }
  },

  retryDetail() {
    if (!this.data.detailId) return
    return this.loadDetail(this.data.detailId)
  },

  closeDetail() {
    this.setData({ detailVisible: false, detailLoading: false, detailError: '' })
  },

  downloadDetail() {
    if (!this.data.detail || !this.data.detail.file) return
    download.downloadAndOpen(this.data.detail.file)
  },

  noop() {},

  goCheckin() {
    wx.switchTab({ url: '/pages/checkin/checkin' })
  },

  async onPullDownRefresh() {
    await this.loadPage(true)
    wx.stopPullDownRefresh()
  }
})
