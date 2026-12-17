const auth = require('../../utils/auth')
const api = require('../../utils/api')
const format = require('../../utils/format')

function todayValue() {
  const d = new Date()
  return d.getFullYear() + '-' + format.pad2(d.getMonth() + 1) + '-' + format.pad2(d.getDate())
}

function mapMessage(m) {
  const isRead = Number(m.isRead) === 1
  const senderName = m.senderName || '系统'
  return Object.assign({}, m, {
    rowKey: String(m.id),
    isRead: isRead,
    senderName: senderName,
    senderInitial: senderName.slice(0, 1),
    createTime: m.createTime || '',
    content: m.content || ''
  })
}

function mapTodo(t) {
  const done = Number(t.status) === 1
  return Object.assign({}, t, {
    rowKey: String(t.id),
    done: done,
    overdue: !done && format.isOverdue(t.deadline),
    deadlineShort: t.deadline ? format.shortTime(t.deadline) : '',
    createTime: t.createTime || ''
  })
}

function defaultTodoForm() {
  return { title: '', content: '', hasDeadline: false, date: todayValue(), time: '20:00' }
}

Page({
  data: {
    activeTab: 'messages',
    messages: [],
    unread: 0,
    messagesLoading: true,
    messagesError: '',
    markingId: 0,
    readingAll: false,
    deletingMessageId: 0,
    detailVisible: false,
    detailMessage: null,
    todos: [],
    todoStats: { total: 0, done: 0, undone: 0, percent: 0 },
    todosLoading: true,
    todosError: '',
    toggleId: 0,
    deletingTodoId: 0,
    todoFormVisible: false,
    todoForm: defaultTodoForm(),
    todoSaving: false,
    todoFormError: ''
  },

  onShow() {
    if (!auth.ensureAuth()) return Promise.resolve()
    return this.loadAll()
  },

  async loadAll() {
    await Promise.all([this.refreshMessages(true), this.refreshTodos(true)])
  },

  switchTab(e) {
    const tab = e.currentTarget.dataset.tab
    if (!tab || tab === this.data.activeTab) return
    this.setData({ activeTab: tab })
    if (tab === 'messages' && this.data.messagesError) this.refreshMessages(true)
    if (tab === 'todos' && this.data.todosError) this.refreshTodos(true)
  },

  async refreshMessages(showSpinner) {
    if (showSpinner !== false) this.setData({ messagesLoading: true, messagesError: '' })
    const results = await Promise.all([
      format.settle(api.myMessages({ silent: true })),
      format.settle(api.unreadCount({ silent: true }))
    ])
    const mr = results[0]
    const ur = results[1]
    if (!mr.ok) {
      const message = (mr.error && mr.error.message) || '消息加载失败，请稍后重试'
      if (showSpinner !== false) this.setData({ messagesLoading: false, messagesError: message })
      else this.setData({ messagesLoading: false })
      return
    }
    const list = Array.isArray(mr.data && mr.data.data) ? mr.data.data.map(mapMessage) : []
    let unread = list.filter(function (m) { return !m.isRead }).length
    if (ur.ok && ur.data && ur.data.data != null) unread = Number(ur.data.data) || 0
    this.setData({
      messages: list,
      unread: unread,
      messagesLoading: false,
      messagesError: ''
    })
  },

  async refreshTodos(showSpinner) {
    if (showSpinner !== false) this.setData({ todosLoading: true, todosError: '' })
    const results = await Promise.all([
      format.settle(api.myTodos({ silent: true })),
      format.settle(api.todoStats({ silent: true }))
    ])
    const tr = results[0]
    const sr = results[1]
    if (!tr.ok) {
      const message = (tr.error && tr.error.message) || '待办加载失败，请稍后重试'
      if (showSpinner !== false) this.setData({ todosLoading: false, todosError: message })
      else this.setData({ todosLoading: false })
      return
    }
    const list = Array.isArray(tr.data && tr.data.data) ? tr.data.data.map(mapTodo) : []
    let stats
    if (sr.ok && sr.data && sr.data.data) {
      const d = sr.data.data
      stats = {
        total: d.total != null ? Number(d.total) : list.length,
        done: d.done != null ? Number(d.done) : list.filter(function (t) { return t.done }).length,
        undone: d.undone != null ? Number(d.undone) : list.filter(function (t) { return !t.done }).length
      }
    } else {
      const done = list.filter(function (t) { return t.done }).length
      stats = { total: list.length, done: done, undone: list.length - done }
    }
    stats.percent = stats.total ? Math.round(stats.done * 100 / stats.total) : 0
    this.setData({
      todos: list,
      todoStats: stats,
      todosLoading: false,
      todosError: ''
    })
  },

  retryMessages() {
    return this.refreshMessages(true)
  },

  retryTodos() {
    return this.refreshTodos(true)
  },

  applyReadLocally(id) {
    const messages = (this.data.messages || []).map(function (m) {
      if (Number(m.id) === Number(id)) return Object.assign({}, m, { isRead: true })
      return m
    })
    const unread = messages.filter(function (m) { return !m.isRead }).length
    let detailMessage = this.data.detailMessage
    if (detailMessage && Number(detailMessage.id) === Number(id)) {
      detailMessage = Object.assign({}, detailMessage, { isRead: true })
    }
    this.setData({ messages: messages, unread: unread, detailMessage: detailMessage })
  },

  async openMessage(e) {
    const id = Number(e.currentTarget.dataset.id)
    const list = this.data.messages || []
    let msg = null
    for (let i = 0; i < list.length; i++) {
      if (Number(list[i].id) === id) { msg = list[i]; break }
    }
    if (!msg) return
    this.setData({ detailVisible: true, detailMessage: msg, messagesError: '' })
    if (!msg.isRead) {
      try {
        await api.markMessageRead(id, { silent: true })
        this.applyReadLocally(id)
        this.refreshMessages(false)
      } catch (err) {
        // 自动已读失败不阻断查看，仍可手动标记
      }
    }
  },

  closeDetail() {
    this.setData({ detailVisible: false })
  },

  async markReadOne(e) {
    const id = Number(e.currentTarget.dataset.id)
    if (!id || this.data.markingId) return
    this.setData({ markingId: id })
    try {
      await api.markMessageRead(id, { silent: true })
      this.applyReadLocally(id)
      wx.showToast({ title: '已标为已读', icon: 'none', duration: 1000 })
      await this.refreshMessages(false)
    } catch (err) {
      wx.showToast({ title: (err && err.message) || '标记失败，请稍后重试', icon: 'none' })
    } finally {
      this.setData({ markingId: 0 })
    }
  },

  async markAllRead() {
    if (this.data.readingAll) return
    if (!this.data.unread) {
      wx.showToast({ title: '没有未读消息', icon: 'none' })
      return
    }
    this.setData({ readingAll: true })
    try {
      await api.markAllRead({ silent: true })
      const messages = (this.data.messages || []).map(function (m) { return Object.assign({}, m, { isRead: true }) })
      let detailMessage = this.data.detailMessage
      if (detailMessage) detailMessage = Object.assign({}, detailMessage, { isRead: true })
      this.setData({ messages: messages, unread: 0, detailMessage: detailMessage })
      wx.showToast({ title: '已全部标为已读', icon: 'success' })
      await this.refreshMessages(false)
    } catch (err) {
      wx.showToast({ title: (err && err.message) || '操作失败，请稍后重试', icon: 'none' })
    } finally {
      this.setData({ readingAll: false })
    }
  },

  async deleteMessage(e) {
    const id = Number(e.currentTarget.dataset.id)
    if (!id || this.data.deletingMessageId) return
    const confirmed = await new Promise(function (resolve) {
      wx.showModal({
        title: '删除消息',
        content: '删除后不可恢复，确定删除这条消息吗？',
        confirmText: '删除',
        confirmColor: '#E5484D',
        success: function (r) { resolve(!!r.confirm) },
        fail: function () { resolve(false) }
      })
    })
    if (!confirmed) return
    this.setData({ deletingMessageId: id })
    try {
      await api.deleteMessage(id, { silent: true })
      const messages = (this.data.messages || []).filter(function (m) { return Number(m.id) !== id })
      const unread = messages.filter(function (m) { return !m.isRead }).length
      const closeDetail = this.data.detailMessage && Number(this.data.detailMessage.id) === id
      this.setData({
        messages: messages,
        unread: unread,
        detailVisible: closeDetail ? false : this.data.detailVisible,
        detailMessage: closeDetail ? null : this.data.detailMessage
      })
      wx.showToast({ title: '消息已删除', icon: 'none', duration: 1000 })
      await this.refreshMessages(false)
    } catch (err) {
      wx.showToast({ title: (err && err.message) || '删除失败，请稍后重试', icon: 'none' })
    } finally {
      this.setData({ deletingMessageId: 0 })
    }
  },

  openTodoForm() {
    this.setData({ todoFormVisible: true, todoForm: defaultTodoForm(), todoFormError: '' })
  },

  closeTodoForm() {
    if (this.data.todoSaving) return
    this.setData({ todoFormVisible: false, todoFormError: '' })
  },

  onTodoTitleInput(e) {
    this.setData({ 'todoForm.title': String(e.detail.value || '').slice(0, 100), todoFormError: '' })
  },

  onTodoContentInput(e) {
    this.setData({ 'todoForm.content': String(e.detail.value || '').slice(0, 500) })
  },

  onDeadlineSwitch(e) {
    this.setData({ 'todoForm.hasDeadline': !!e.detail.value, todoFormError: '' })
  },

  onDateChange(e) {
    this.setData({ 'todoForm.date': e.detail.value })
  },

  onTimeChange(e) {
    this.setData({ 'todoForm.time': e.detail.value })
  },

  async saveTodo() {
    if (this.data.todoSaving) return
    const form = this.data.todoForm || {}
    const title = String(form.title || '').trim()
    if (!title) {
      this.setData({ todoFormError: '请填写待办标题' })
      return
    }
    let deadline = null
    if (form.hasDeadline) {
      if (!form.date || !form.time) {
        this.setData({ todoFormError: '请选择完整的截止日期和时间' })
        return
      }
      deadline = form.date + ' ' + form.time + ':00'
    }
    const body = { title: title, content: String(form.content || '').trim(), deadline: deadline }
    this.setData({ todoSaving: true, todoFormError: '' })
    try {
      await api.addTodo(body, { silent: true })
      this.setData({ todoSaving: false, todoFormVisible: false, todoFormError: '' })
      wx.showToast({ title: '待办已添加', icon: 'success' })
      await this.refreshTodos(false)
    } catch (err) {
      this.setData({ todoSaving: false, todoFormError: (err && err.message) || '添加失败，请稍后重试' })
      wx.showToast({ title: (err && err.message) || '添加失败，请稍后重试', icon: 'none' })
    }
  },

  async toggleTodo(e) {
    const id = Number(e.currentTarget.dataset.id)
    if (!id || this.data.toggleId) return
    const list = this.data.todos || []
    let todo = null
    for (let i = 0; i < list.length; i++) {
      if (Number(list[i].id) === id) { todo = list[i]; break }
    }
    if (!todo) return
    const nextStatus = todo.done ? 0 : 1
    this.setData({ toggleId: id, todosError: '' })
    try {
      // 注意：后端 PUT /biz/todo/{id} 会整体覆盖 content/deadline，所以这里必须回传原字段
      await api.updateTodo(id, {
        title: todo.title,
        content: todo.content || '',
        deadline: todo.deadline || null,
        status: nextStatus
      }, { silent: true })
      wx.showToast({ title: nextStatus === 1 ? '已完成，真棒' : '已标记为未完成', icon: nextStatus === 1 ? 'success' : 'none', duration: 1000 })
      await this.refreshTodos(false)
    } catch (err) {
      wx.showToast({ title: (err && err.message) || '操作失败，请稍后重试', icon: 'none' })
    } finally {
      this.setData({ toggleId: 0 })
    }
  },

  async deleteTodo(e) {
    const id = Number(e.currentTarget.dataset.id)
    if (!id || this.data.deletingTodoId) return
    const confirmed = await new Promise(function (resolve) {
      wx.showModal({
        title: '删除待办',
        content: '删除后不可恢复，确定删除这条待办吗？',
        confirmText: '删除',
        confirmColor: '#E5484D',
        success: function (r) { resolve(!!r.confirm) },
        fail: function () { resolve(false) }
      })
    })
    if (!confirmed) return
    this.setData({ deletingTodoId: id })
    try {
      await api.deleteTodo(id, { silent: true })
      wx.showToast({ title: '待办已删除', icon: 'none', duration: 1000 })
      await this.refreshTodos(false)
    } catch (err) {
      wx.showToast({ title: (err && err.message) || '删除失败，请稍后重试', icon: 'none' })
    } finally {
      this.setData({ deletingTodoId: 0 })
    }
  },

  noop() {},

  async onPullDownRefresh() {
    await this.loadAll()
    wx.stopPullDownRefresh()
  }
})
