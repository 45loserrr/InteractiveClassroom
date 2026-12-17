/**
 * 后端接口清单（只读现有接口，不改后端）。
 * 业务接口均以 /biz 开头，返回 { code: 200, msg, data }。
 * 每个方法最后一个参数可传 opts（如 { silent: true }）。
 */
const http = require('./request')

const get = http.get
const post = http.post
const put = http.put
const del = http.del

module.exports = {
  // ===== 登录 / 会话 =====
  login(username, password) {
    return post('/login', { username: username, password: password },
      { auth: false, silent: true, noRedirect: true })
  },
  getInfo(opts) {
    return get('/getInfo', undefined, Object.assign({ silent: true, noRedirect: true }, opts || {}))
  },
  logout(opts) {
    return post('/logout', {}, Object.assign({ silent: true, noRedirect: true }, opts || {}))
  },

  // ===== 签到 / 入课 =====
  checkin(code, opts) {
    return post('/biz/checkin', { code: code }, opts)
  },
  joinClassroom(code, opts) {
    return post('/biz/member/join', { code: code }, opts)
  },
  myCheckins(opts) {
    return get('/biz/checkin/my', undefined, opts)
  },
  myCheckinStats(opts) {
    return get('/biz/checkin/my/stats', undefined, opts)
  },

  // ===== 课堂答题 =====
  listExercises(classroomId, opts) {
    return get('/biz/exercise/list', { classroomId: classroomId }, opts)
  },
  submitAnswer(data, opts) {
    return post('/biz/answer', data, opts)
  },
  myAnswers(studentId, opts) {
    return get('/biz/answer/my', { studentId: studentId }, opts)
  },
  wrongAnswers(studentId, classroomId, opts) {
    return get('/biz/answer/wrong', { studentId: studentId, classroomId: classroomId }, opts)
  },

  // ===== 在线练习 =====
  listPractices(opts) {
    // 旧学生端不传 classroomId：练习可能属于其它课堂（演示练习在课堂 2），列表必须全部可见
    return get('/biz/practice/list', undefined, opts)
  },
  getPractice(id, opts) {
    return get('/biz/practice/' + id, undefined, opts)
  },
  answerPractice(id, data, opts) {
    return post('/biz/practice/' + id + '/answer', data, opts)
  },
  getPracticeStats(id, opts) {
    return get('/biz/practice/' + id + '/stats', undefined, opts)
  },

  // ===== 作业 =====
  listHomeworks(classroomId, opts) {
    return get('/biz/homework/student/list', classroomId ? { classroomId: classroomId } : undefined, opts)
  },
  submitHomework(data, opts) {
    return post('/biz/homework/submit', data, opts)
  },

  // ===== 公示成绩 =====
  myGrades(opts) {
    return get('/biz/grade/my', undefined, opts)
  },

  // ===== 课堂心情 =====
  getActiveMood(classroomId, opts) {
    return get('/biz/mood/active', { classroomId: classroomId }, opts)
  },
  submitMood(data, opts) {
    return post('/biz/mood/submit', data, opts)
  },

  // ===== 课件与附件 =====
  listFiles(params, opts) {
    return get('/biz/file/list', params, opts)
  },
  fileSummary(params, opts) {
    return get('/biz/file/summary', params, opts)
  },
  getFile(id, opts) {
    return get('/biz/file/' + id, undefined, opts)
  },

  // ===== 消息 =====
  myMessages(opts) {
    return get('/biz/message/my', undefined, opts)
  },
  unreadCount(opts) {
    return get('/biz/message/unread', undefined, opts)
  },
  markMessageRead(id, opts) {
    return put('/biz/message/' + id + '/read', {}, opts)
  },
  markAllRead(opts) {
    return put('/biz/message/readAll', {}, opts)
  },
  deleteMessage(id, opts) {
    return del('/biz/message/' + id, undefined, opts)
  },

  // ===== 待办 =====
  myTodos(opts) {
    return get('/biz/todo/my', undefined, opts)
  },
  todoStats(opts) {
    return get('/biz/todo/stats', undefined, opts)
  },
  addTodo(data, opts) {
    return post('/biz/todo', data, opts)
  },
  updateTodo(id, data, opts) {
    return put('/biz/todo/' + id, data, opts)
  },
  deleteTodo(id, opts) {
    return del('/biz/todo/' + id, undefined, opts)
  }
}
