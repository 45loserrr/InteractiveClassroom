
const http = require('./request')

const get = http.get
const post = http.post
const put = http.put
const del = http.del

module.exports = {
  login(username, password) {
    return post('/api/auth/login', { username: username, password: password },
      { auth: false, silent: true, noRedirect: true })
  },
  logout(opts) {
    return post('/api/auth/logout', {}, Object.assign({ silent: true, noRedirect: true }, opts || {}))
  },
  changePassword(data, opts) {
    return put('/api/auth/password', data, opts)
  },

  checkin(code, opts) {
    return post('/api/checkin', { code: code }, opts)
  },
  joinClassroom(code, opts) {
    return post('/api/member/join', { code: code }, opts)
  },
  myCheckins(opts) {
    return get('/api/checkin/my', undefined, opts)
  },
  myCheckinStats(opts) {
    return get('/api/checkin/my/stats', undefined, opts)
  },

  listExercises(classroomId, opts) {
    return get('/api/exercise/list', { classroomId: classroomId }, opts)
  },
  submitAnswer(data, opts) {
    return post('/api/answer', data, opts)
  },
  myAnswers(studentId, opts) {
    return get('/api/answer/my', { studentId: studentId }, opts)
  },
  wrongAnswers(studentId, classroomId, opts) {
    return get('/api/answer/wrong', { studentId: studentId, classroomId: classroomId }, opts)
  },

  listPractices(opts) {
    return get('/api/practice/list', undefined, opts)
  },
  getPractice(id, opts) {
    return get('/api/practice/' + id, undefined, opts)
  },
  answerPractice(id, data, opts) {
    return post('/api/practice/' + id + '/answer', data, opts)
  },
  getPracticeStats(id, opts) {
    return get('/api/practice/' + id + '/stats', undefined, opts)
  },

  listHomeworks(classroomId, opts) {
    return get('/api/homework/student/list', classroomId ? { classroomId: classroomId } : undefined, opts)
  },
  submitHomework(data, opts) {
    return post('/api/homework/submit', data, opts)
  },

  myGrades(opts) {
    return get('/api/grade/my', undefined, opts)
  },

  getActiveMood(classroomId, opts) {
    return get('/api/mood/active', { classroomId: classroomId }, opts)
  },
  submitMood(data, opts) {
    return post('/api/mood/submit', data, opts)
  },

  listFiles(params, opts) {
    return get('/api/file/list', params, opts)
  },
  fileSummary(params, opts) {
    return get('/api/file/summary', params, opts)
  },
  getFile(id, opts) {
    return get('/api/file/' + id, undefined, opts)
  },

  myMessages(opts) {
    return get('/api/message/my', undefined, opts)
  },
  unreadCount(opts) {
    return get('/api/message/unread', undefined, opts)
  },
  markMessageRead(id, opts) {
    return put('/api/message/' + id + '/read', {}, opts)
  },
  markAllRead(opts) {
    return put('/api/message/readAll', {}, opts)
  },
  deleteMessage(id, opts) {
    return del('/api/message/' + id, undefined, opts)
  },

  myTodos(opts) {
    return get('/api/todo/my', undefined, opts)
  },
  todoStats(opts) {
    return get('/api/todo/stats', undefined, opts)
  },
  addTodo(data, opts) {
    return post('/api/todo', data, opts)
  },
  updateTodo(id, data, opts) {
    return put('/api/todo/' + id, data, opts)
  },
  deleteTodo(id, opts) {
    return del('/api/todo/' + id, undefined, opts)
  },
  activeNotices(audience, opts) {
    return get('/api/notice/active', { audience: audience || 'student' }, opts)
  },
  viewNotice(id, opts) {
    return post('/api/notice/' + id + '/view', {}, opts)
  }
}
