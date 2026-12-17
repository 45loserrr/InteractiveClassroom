#!/usr/bin/env node
/**
 * 真实后端只读接口冒烟（不写数据库）：
 * 用 stu01 / stu06 账号登录 → 校验小程序用到的全部 GET 接口真实返回结构与关键字段。
 * 需要后端已启动（默认 http://127.0.0.1:8081）。
 *
 * 运行：node tests/api-smoke.js
 */
const config = require('../utils/config')

const BASE = config.BASE_URL
const results = []
let failed = 0

function check(name, condition, detail) {
  results.push({ name: name, ok: !!condition, detail: condition ? '' : (detail || '') })
  if (!condition) failed++
  console.log((condition ? '  ✓ ' : '  ✗ ') + name + (condition || !detail ? '' : ' — ' + detail))
}

async function http(pathname, options) {
  options = options || {}
  const headers = Object.assign({}, options.headers || {})
  if (options.token) headers.Authorization = 'Bearer ' + options.token
  if (options.body !== undefined) headers['Content-Type'] = 'application/json'
  const res = await fetch(BASE + pathname, {
    method: options.method || 'GET',
    headers: headers,
    body: options.body !== undefined ? JSON.stringify(options.body) : undefined,
    signal: AbortSignal.timeout(15000)
  })
  const text = await res.text()
  let body = null
  try { body = text ? JSON.parse(text) : null } catch (e) { body = text }
  return { status: res.status, body: body, raw: text, headers: res.headers }
}

async function login(username, password) {
  const r = await http('/login', { method: 'POST', body: { username: username, password: password || '123456' } })
  if (r.status !== 200 || !r.body || r.body.code !== 200 || !r.body.token) {
    throw new Error('登录失败 ' + username + '：HTTP ' + r.status + ' ' + JSON.stringify(r.body).slice(0, 200))
  }
  return r.body.token
}

async function get(token, pathname) {
  const r = await http(pathname, { token: token })
  return r
}

function okBody(r, label) {
  if (r.status !== 200) throw new Error(label + ' HTTP ' + r.status + '：' + JSON.stringify(r.body).slice(0, 200))
  if (!r.body || r.body.code !== 200) throw new Error(label + ' 业务失败：' + JSON.stringify(r.body).slice(0, 240))
  return r.body.data
}

async function main() {
  console.log('后端：' + BASE)
  // 连通性
  try {
    const home = await fetch(BASE + '/', { signal: AbortSignal.timeout(5000) })
    check('后端 8081 可访问', home.status === 200, 'HTTP ' + home.status)
  } catch (e) {
    check('后端 8081 可访问', false, e.message + '（请先启动后端再跑本脚本）')
    return
  }

  // 登录 / 角色
  const token = await login('stu01')
  check('POST /login {username,password} 无验证码直接返回 token', typeof token === 'string' && token.length > 20)
  const infoR = await get(token, '/getInfo')
  // /getInfo 是 RuoYi AjaxResult：user/roles/permissions 放在顶层，没有 data 字段
  if (infoR.status !== 200 || !infoR.body || infoR.body.code !== 200) throw new Error('/getInfo 失败：' + JSON.stringify(infoR.body).slice(0, 200))
  const info = infoR.body
  check('GET /getInfo 返回 user + roles，stu01 为 student', info && info.user && info.user.userId === 2 &&
    Array.isArray(info.roles) && info.roles.indexOf('student') >= 0, JSON.stringify(info && info.roles))
  check('学生权限包含 biz:homework:access', Array.isArray(info.permissions) && info.permissions.indexOf('biz:homework:access') >= 0,
    JSON.stringify(info.permissions))

  // 未登录 / 无效 token → 401（HTTP 状态或业务 code 任一为 401）
  let unauth = null
  try { unauth = await get('invalid-token-for-smoke', '/biz/checkin/my') } catch (e) { unauth = { error: e.message } }
  check('无效 token 请求 /biz 返回 401（HTTP 或业务 code）', !!unauth && (unauth.status === 401 || (unauth.body && unauth.body.code === 401)),
    JSON.stringify(unauth && { status: unauth.status, body: unauth.body }))

  // 教师账号角色（前端应拒绝进入学生端）
  const teacherToken = await login('teacher')
  const teacherInfoR = await get(teacherToken, '/getInfo')
  const teacherInfo = teacherInfoR.body || {}
  check('教师账号 /getInfo 不含 student 角色（前端据此拒绝）', Array.isArray(teacherInfo.roles) && teacherInfo.roles.indexOf('student') < 0,
    JSON.stringify(teacherInfo.roles))

  console.log('\n[stu01] 手机端页面用到的只读接口：')

  // 签到
  const checkins = okBody(await get(token, '/biz/checkin/my'), '/biz/checkin/my')
  check('签到记录 /biz/checkin/my：数组且含 classroomId/classroomName/createTime', Array.isArray(checkins) && checkins.length > 0 &&
    checkins.every(function (x) { return x.classroomId && 'classroomName' in x && x.createTime }), JSON.stringify(checkins && checkins[0]))
  const checkinStats = okBody(await get(token, '/biz/checkin/my/stats'), '/biz/checkin/my/stats')
  check('签到统计 /biz/checkin/my/stats：total/monthCount/lastTime/lastClassroomName',
    checkinStats && typeof checkinStats.total === 'number' && typeof checkinStats.monthCount === 'number' &&
    'lastTime' in checkinStats && 'lastClassroomName' in checkinStats, JSON.stringify(checkinStats))

  // 课堂答题
  const exercises = okBody(await get(token, '/biz/exercise/list?classroomId=1'), '/biz/exercise/list')
  check('题目 /biz/exercise/list?classroomId=1：数组且有 id/title/options', Array.isArray(exercises) && exercises.length > 0 &&
    exercises.every(function (q) { return q.id && q.title && q.options }))
  check('学生题目列表不下发 answer / analysis', exercises.every(function (q) { return !('answer' in q) && !('analysis' in q) }))
  const myAnswers = okBody(await get(token, '/biz/answer/my?studentId=2'), '/biz/answer/my')
  check('我的记录 /biz/answer/my?studentId=2：total/correctCount/rate/list', myAnswers && typeof myAnswers.total === 'number' &&
    typeof myAnswers.correctCount === 'number' && typeof myAnswers.rate === 'number' && Array.isArray(myAnswers.list) && myAnswers.list.length > 0,
    JSON.stringify(myAnswers && { total: myAnswers.total, correctCount: myAnswers.correctCount, rate: myAnswers.rate }))
  const wrong = okBody(await get(token, '/biz/answer/wrong?studentId=2&classroomId=1'), '/biz/answer/wrong')
  check('错题本 /biz/answer/wrong：数组且含 title/options/chooseOption/rightAnswer', Array.isArray(wrong) &&
    wrong.every(function (q) { return q.exerciseId && q.title && q.options && q.chooseOption && q.rightAnswer }),
    'wrong=' + (Array.isArray(wrong) ? wrong.length : typeof wrong))

  // 在线练习
  const practices = okBody(await get(token, '/biz/practice/list'), '/biz/practice/list')
  check('练习列表 /biz/practice/list：数组', Array.isArray(practices), JSON.stringify(practices))
  if (Array.isArray(practices) && practices.length) {
    const pid = practices[0].id
    const detail = okBody(await get(token, '/biz/practice/' + pid), '/biz/practice/' + pid)
    check('练习详情 /biz/practice/' + pid + '：{practice, questions}，题目不下发答案', detail && detail.practice &&
      Array.isArray(detail.questions) && detail.questions.every(function (q) { return q.exerciseId && q.title && q.options && !('answer' in q) }),
      JSON.stringify(detail && detail.questions && detail.questions[0]))
    const stats = okBody(await get(token, '/biz/practice/' + pid + '/stats'), '/biz/practice/' + pid + '/stats')
    check('练习统计：personCount/answerCount/correctRate/weak', stats && typeof stats.personCount === 'number' &&
      typeof stats.answerCount === 'number' && typeof stats.correctRate === 'number' && Array.isArray(stats.weak), JSON.stringify(stats))
  }

  // 作业
  const homeworks = okBody(await get(token, '/biz/homework/student/list?classroomId=1'), '/biz/homework/student/list')
  check('作业列表 /biz/homework/student/list?classroomId=1：200 成功（biz:homework:access 已生效）', Array.isArray(homeworks), JSON.stringify(homeworks))
  if (Array.isArray(homeworks) && homeworks.length) {
    const hw = homeworks[0]
    check('作业字段：title/deadline/fullScore/submitted/mine', hw.title && 'deadline' in hw && 'fullScore' in hw && 'submitted' in hw)
    check('作业学生接口已返回 exerciseId / questionTitle / options（可直接渲染题干与选项）',
      hw.exerciseId != null && !!hw.questionTitle && typeof hw.options === 'string' && hw.options.length > 0, Object.keys(hw).join(','))
  }

  // 成绩
  const grades = okBody(await get(token, '/biz/grade/my'), '/biz/grade/my')
  check('公示成绩 /biz/grade/my：stu01 有公示，含 classroomName/endTime/score/rank/details', Array.isArray(grades) && grades.length > 0 &&
    grades[0] && grades[0].classroomName && grades[0].endTime && grades[0].score !== undefined && grades[0].rank !== undefined &&
    Array.isArray(grades[0].details), JSON.stringify(grades && grades[0]).slice(0, 300))

  // 心情
  const mood = okBody(await get(token, '/biz/mood/active?classroomId=1'), '/biz/mood/active')
  check('当前心情采集 /biz/mood/active?classroomId=1：有批次时含 batchId/question/emojis/endTime', mood === null ||
    (mood.batchId && Array.isArray(mood.emojis) && mood.emojis.length > 0 && 'endTime' in mood),
    JSON.stringify(mood))

  // 文件
  const files = okBody(await get(token, '/biz/file/list?classroomId=1&page=1&pageSize=10'), '/biz/file/list')
  check('文件列表：分页 {rows,total,page,pageSize}，学生仅见 visibility=classroom', files && Array.isArray(files.rows) && typeof files.total === 'number' &&
    files.rows.every(function (f) { return f.visibility === 'classroom' }), JSON.stringify(files && files.rows && files.rows[0]))
  const fileSummary = okBody(await get(token, '/biz/file/summary?classroomId=1'), '/biz/file/summary')
  check('文件统计：count/bytes/downloads/bytesByType', fileSummary && typeof fileSummary.count === 'number' &&
    typeof fileSummary.bytes === 'number' && typeof fileSummary.downloads === 'number' && fileSummary.bytesByType, JSON.stringify(fileSummary))
  if (files && files.rows && files.rows.length) {
    const fid = files.rows[0].id
    const detail = okBody(await get(token, '/biz/file/' + fid), '/biz/file/' + fid)
    check('文件详情：{file, references}', detail && detail.file && detail.file.id === fid && Array.isArray(detail.references))
    const dl = await fetch(BASE + '/biz/file/' + fid + '/download', { headers: { Authorization: 'Bearer ' + token }, signal: AbortSignal.timeout(15000) })
    const bytes = Buffer.from(await dl.arrayBuffer())
    check('文件下载带 Bearer token：HTTP 200 + 附件响应头 + 非空字节', dl.status === 200 && bytes.length > 0 &&
      /attachment/i.test(dl.headers.get('content-disposition') || '') && /octet-stream/i.test(dl.headers.get('content-type') || ''),
      'status=' + dl.status + ' bytes=' + bytes.length + ' cd=' + dl.headers.get('content-disposition'))
  }

  // 消息 / 待办
  const messages = okBody(await get(token, '/biz/message/my'), '/biz/message/my')
  check('我的消息 /biz/message/my：数组，含 title/content/isRead/createTime/senderName', Array.isArray(messages) &&
    messages.every(function (m) { return m.id && m.title && 'content' in m && 'isRead' in m && m.createTime && m.senderName }),
    JSON.stringify(messages && messages[0]))
  const unread = okBody(await get(token, '/biz/message/unread'), '/biz/message/unread')
  check('未读统计 /biz/message/unread：数字', typeof unread === 'number', String(unread))
  const todos = okBody(await get(token, '/biz/todo/my'), '/biz/todo/my')
  check('我的待办 /biz/todo/my：数组，含 title/status/deadline/content', Array.isArray(todos) &&
    todos.every(function (t) { return t.id && t.title && 'status' in t && 'content' in t }), JSON.stringify(todos && todos[0]))
  const todoStats = okBody(await get(token, '/biz/todo/stats'), '/biz/todo/stats')
  check('待办统计 /biz/todo/stats：total/done/undone', todoStats && typeof todoStats.total === 'number' &&
    typeof todoStats.done === 'number' && typeof todoStats.undone === 'number' && todoStats.total === todoStats.done + todoStats.undone,
    JSON.stringify(todoStats))

  // 演示账号 stu06：成绩为空（空状态演示），作业有数据
  console.log('\n[stu06] 演示账号（在线练习 / 空成绩）：')
  const t06 = await login('stu06')
  const info06 = (await get(t06, '/getInfo')).body || {}
  check('stu06 登录成功且为 student（userId=7）', info06.user && info06.user.userId === 7 && info06.roles.indexOf('student') >= 0)
  const grades06 = okBody(await get(t06, '/biz/grade/my'), 'stu06 /biz/grade/my')
  check('stu06 暂无公示成绩（返回空数组）', Array.isArray(grades06) && grades06.length === 0, JSON.stringify(grades06))
  const hw06 = okBody(await get(t06, '/biz/homework/student/list?classroomId=1'), 'stu06 homework')
  check('stu06 可读取作业列表', Array.isArray(hw06))
  const ans06 = okBody(await get(t06, '/biz/answer/my?studentId=7'), 'stu06 /biz/answer/my')
  check('stu06 答题记录接口可用', ans06 && typeof ans06.total === 'number' && Array.isArray(ans06.list))
}

main().then(function () {
  console.log('\n结果：' + (results.length - failed) + ' / ' + results.length + ' 项通过')
  if (failed) {
    console.error('接口冒烟失败 ' + failed + ' 项')
    process.exit(1)
  }
  console.log('✓ 真实后端只读接口冒烟全部通过')
}).catch(function (err) {
  console.error('\n接口冒烟异常：' + (err && err.stack || err))
  process.exit(1)
})
