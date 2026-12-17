#!/usr/bin/env node
/**
 * 页面运行时自测（Node 模拟 wx + 真实后端读取 + 写操作 mock 拦截）：
 * - 用真实学生账号 stu01 走登录 → 首页 → 签到 → 答题 → 练习 → 作业 → 成绩 → 心情 → 文件 → 消息/待办 → 个人中心
 * - 写接口（签到成功、提交答案、练习作答、作业提交、心情提交、消息已读/删除、待办增删改、退出）用 mock 拦截并校验请求体，
 *   不修改演示数据库；唯一真实写请求是 stu01 再次调用 member/join（已入课幂等，无数据变化）。
 * - 额外验证：教师账号被拒绝、401 失效回登录页、stu06 空成绩、mood 无批次、消息/待办完整交互（独立内存 mock）。
 *
 * 运行：node tests/runtime-smoke.js（需后端 8081 已启动）
 */
const { createRuntime, loadPage, waitFor, sleep, clone } = require('./runtime')

const results = []
let currentSection = ''

function section(title) {
  currentSection = title
  console.log('\n[' + title + ']')
}

function check(name, condition, detail) {
  const ok = !!condition
  results.push({ section: currentSection, name: name, ok: ok })
  if (ok) console.log('  ✓ ' + name)
  else console.log('  ✗ ' + name + (detail !== undefined ? ' — ' + (typeof detail === 'string' ? detail : JSON.stringify(detail)) : ''))
}

function lastReq(runtime, method, pathname, predicate) {
  const list = runtime.state.requests.filter(function (r) {
    return r.method === method && r.path === pathname && (!predicate || predicate(r))
  })
  return list.length ? list[list.length - 1] : null
}

function apiOk(runtime, method, pathname, predicate) {
  const r = lastReq(runtime, method, pathname, predicate)
  return !!r && r.code === 200
}

async function loginThroughPage(runtime, username, password) {
  const page = loadPage(runtime, 'pages/login/login.js')
  await page.onLoad({})
  page.onUsernameInput({ detail: { value: username } })
  page.onPasswordInput({ detail: { value: password } })
  await page.submitLogin()
  return page
}

async function main() {
  // ============================================================
  section('1. 登录页（真实 /login + /getInfo）')
  const rt = createRuntime()
  const loginPage = loadPage(rt, 'pages/login/login.js')
  await loginPage.onLoad({})
  check('登录页初始预填演示账号 stu01 / 123456', loginPage.data.username === 'stu01' && loginPage.data.password === '123456')
  const navMark = rt.state.nav.length
  await loginPage.submitLogin()
  check('提交登录后无错误、loading 复位', loginPage.data.error === '' && loginPage.data.loading === false, loginPage.data.error)
  check('token 已写入 Storage（mp_token）', typeof rt.wx.getStorageSync('mp_token') === 'string' && rt.wx.getStorageSync('mp_token').length > 20)
  const storedUser = rt.wx.getStorageSync('mp_user') || {}
  check('学生信息写入 Storage：userId=2 / userName=stu01 / 角色 student', storedUser.userId === 2 && storedUser.userName === 'stu01' && storedUser.roles.indexOf('student') >= 0)
  check('登录成功 switchTab 到首页', rt.state.nav.slice(navMark).some(function (n) { return n.type === 'switchTab' && n.url === '/pages/index/index' }))
  check('真实请求 /login、/getInfo 均 code=200', apiOk(rt, 'POST', '/login') && apiOk(rt, 'GET', '/getInfo'))
  const token = rt.wx.getStorageSync('mp_token')

  // 教师账号被拒（独立运行时）
  const rtTeacher = createRuntime()
  const teacherPage = await loginThroughPage(rtTeacher, 'teacher', '123456')
  check('教师账号登录被拒绝：提示仅学生可用', teacherPage.data.error.indexOf('仅学生') >= 0, teacherPage.data.error)
  check('教师账号登录失败后未保留 token', !rtTeacher.wx.getStorageSync('mp_token') && !rtTeacher.wx.getStorageSync('mp_user'))
  check('教师账号未跳转首页', !rtTeacher.state.nav.some(function (n) { return n.url === '/pages/index/index' }))

  // ============================================================
  section('2. 首页 / 工作台')
  let mark = rt.mark()
  const home = loadPage(rt, 'pages/index/index.js')
  await home.onShow()
  const hreq = rt.state.requests.slice(mark)
  check('首页 onShow 正常加载，无加载错误', home.data.loaded === true && home.data.loadError === '', home.data.loadError)
  check('展示当前课堂：软件工程（默认课堂 1）', home.data.classroom.id === 1 && home.data.classroom.name === '软件工程' && home.data.classroom.code === 'DEMO01')
  check('展示 8 个学习模块', Array.isArray(home.data.modules) && home.data.modules.length === 8, home.data.modules && home.data.modules.length)
  check('签到统计数据来自 /biz/checkin/my/stats 且 total > 0', home.data.stats.total > 0 && apiOk(rt, 'GET', '/biz/checkin/my/stats'))
  check('首页并行请求均成功（签到统计/未读/待办/心情/成绩/作业/答题）',
    ['/biz/checkin/my/stats', '/biz/message/unread', '/biz/todo/stats', '/biz/mood/active', '/biz/grade/my', '/biz/homework/student/list', '/biz/answer/my'].every(function (p) {
      return hreq.some(function (r) { return r.path === p && r.code === 200 })
    }), hreq.map(function (r) { return r.path + ':' + r.code }).join(' '))
  home.copyCode()
  check('复制课堂口令写入剪贴板 DEMO01', rt.state.clipboard[rt.state.clipboard.length - 1] === 'DEMO01')

  // ============================================================
  section('3. 签到页（真实读取 + 幂等入课 + 写操作 mock）')
  mark = rt.mark()
  const checkin = loadPage(rt, 'pages/checkin/checkin.js')
  checkin.onLoad()
  await checkin.onShow()
  check('签到页默认口令 DEMO01', checkin.data.codeInput === 'DEMO01')
  check('签到记录来自真实接口，历史 > 0 且含当前课堂', checkin.data.history.length > 0 && checkin.data.history.some(function (h) { return h.isCurrent && h.classroomName === '软件工程' }))
  check('签到统计来自真实接口，total > 0、最近签到有课堂名', checkin.data.stats.total > 0 && checkin.data.stats.lastClassroomName === '软件工程')
  check('真实请求 /biz/checkin/my 与 /my/stats 均 200', apiOk(rt, 'GET', '/biz/checkin/my') && apiOk(rt, 'GET', '/biz/checkin/my/stats'))

  checkin.setData({ codeInput: 'AB' })
  await checkin.handleCheckin()
  check('口令不足 6 位：行内提示且不发请求', checkin.data.notice.type === 'error' && checkin.data.notice.text.indexOf('6 位') >= 0, checkin.data.notice.text)

  // 真实调用“仅加入课堂”：stu01 已是软件工程成员，幂等，无数据变化
  checkin.setData({ codeInput: 'demo01' })
  checkin.onCodeInput({ detail: { value: 'demo01' } })
  check('口令输入自动转大写、仅保留字母数字', checkin.data.codeInput === 'DEMO01')
  checkin.setData({ codeInput: 'DEMO01' })
  await checkin.handleJoin()
  const joinReq = lastReq(rt, 'POST', '/biz/member/join')
  check('仅加入课堂：POST /biz/member/join {code:"DEMO01"} 成功', joinReq && joinReq.code === 200 && joinReq.data && joinReq.data.code === 'DEMO01', joinReq && joinReq.data)
  check('加入成功提示并写入当前课堂（id=1/name/口令）', checkin.data.notice.type === 'success' && checkin.data.notice.text.indexOf('已加入课堂') >= 0 &&
    rt.wx.getStorageSync('mp_classroom_id') === 1 && rt.wx.getStorageSync('mp_classroom_name') === '软件工程' && rt.wx.getStorageSync('mp_classroom_code') === 'DEMO01', checkin.data.notice.text)

  // mock：签到成功
  let removeMock = rt.addMock({
    method: 'POST', path: '/biz/checkin',
    response: { code: 200, msg: '签到成功', data: { id: 101, classroomId: 1, classroomName: '软件工程', classroomCode: 'DEMO01', studentId: 2, studentName: '张三', createTime: '2026-12-17 23:00:00', batchId: null } }
  })
  checkin.setData({ codeInput: 'DEMO01', notice: { type: '', text: '' }, lastSuccess: null })
  await checkin.handleCheckin()
  const signReq = lastReq(rt, 'POST', '/biz/checkin')
  check('签到成功（mock）：POST /biz/checkin {code:"DEMO01"}', signReq && signReq.mocked === true && signReq.data && signReq.data.code === 'DEMO01')
  check('签到成功提示 + 可继续答题 + 当前课堂更新', checkin.data.notice.type === 'success' && checkin.data.notice.text.indexOf('签到成功') >= 0 && !!checkin.data.lastSuccess && checkin.data.classroom.id === 1)
  removeMock()
  // mock：签到业务失败（如已签到）
  removeMock = rt.addMock({ method: 'POST', path: '/biz/checkin', response: { code: 500, msg: '你已经签到过了（本批次）' } })
  checkin.setData({ notice: { type: '', text: '' }, lastSuccess: null })
  await checkin.handleCheckin()
  check('签到业务失败：保留后端 msg 作为行内错误', checkin.data.notice.type === 'error' && checkin.data.notice.text.indexOf('已经签到过') >= 0 && checkin.data.lastSuccess === null, checkin.data.notice.text)
  removeMock()
  checkin.useRecord({ currentTarget: { dataset: { index: 0 } } })
  check('签到记录“继续答题”跳转 /pages/answer/answer', rt.state.nav[rt.state.nav.length - 1].url === '/pages/answer/answer')

  // ============================================================
  section('4. 课堂答题（真实读取 + 提交 mock）')
  mark = rt.mark()
  const answer = loadPage(rt, 'pages/answer/answer.js')
  await answer.onShow()
  check('课堂题目加载成功（真实 /biz/exercise/list）', answer.data.exercises.length > 0 && answer.data.exercisesError === '' && answer.data.exercises[0].optionsList.length >= 2)
  check('我的记录加载成功：total > 0、正确率有效', answer.data.records.length > 0 && answer.data.recordSummary.total > 0 && answer.data.recordError === '' && answer.data.recordSummary.rate > 0)
  check('错题本加载成功（真实 /biz/answer/wrong）', answer.data.wrongError === '' && Array.isArray(answer.data.wrong) && answer.data.wrong.length > 0)
  check('三个真实 GET 均 200', apiOk(rt, 'GET', '/biz/exercise/list') && apiOk(rt, 'GET', '/biz/answer/my') && apiOk(rt, 'GET', '/biz/answer/wrong'))
  const q0 = answer.data.exercises[0]
  const q1 = answer.data.exercises[1]
  check('题目数据不含 answer/analysis（防泄题）', !('answer' in q0) && !('analysis' in q0))
  let removeAnswerMock = rt.addMock({
    method: 'POST', path: '/biz/answer',
    response: function (req) {
      const body = req.body || {}
      const correct = body.chooseOption === 'A'
      return { code: 200, msg: '提交成功', data: { correct: correct, rightAnswer: correct ? 'A' : 'B' } }
    }
  })
  answer.chooseOption({ currentTarget: { dataset: { qid: q0.id, value: 'A' } } })
  check('选择选项后 selected 更新', answer.data.exercises[0].selected === 'A')
  await answer.submitAnswer({ currentTarget: { dataset: { qid: q0.id } } })
  const ansReq1 = lastReq(rt, 'POST', '/biz/answer')
  check('提交答题：body 含 exerciseId/studentId(=2)/chooseOption', ansReq1 && ansReq1.data && ansReq1.data.exerciseId === q0.id && ansReq1.data.studentId === 2 && ansReq1.data.chooseOption === 'A', ansReq1 && ansReq1.data)
  check('答对：显示回答正确与正确答案 A', answer.data.exercises[0].result && answer.data.exercises[0].result.correct === true && answer.data.exercises[0].result.rightLabel.indexOf('A') === 0)
  answer.chooseOption({ currentTarget: { dataset: { qid: q1.id, value: 'C' } } })
  await answer.submitAnswer({ currentTarget: { dataset: { qid: q1.id } } })
  check('答错：显示错误、正确答案 B 与你的选择', answer.data.exercises[1].result && answer.data.exercises[1].result.correct === false && answer.data.exercises[1].result.rightAnswer === 'B' && answer.data.exercises[1].result.rightLabel.indexOf('B') === 0)
  await waitFor(function () { return answer.data.recordLoading === false && answer.data.wrongLoading === false }, 4000, '答题后刷新记录')
  check('答题后自动刷新“我的记录/错题本”接口', apiOk(rt, 'GET', '/biz/answer/my') && apiOk(rt, 'GET', '/biz/answer/wrong'))
  removeAnswerMock()

  // 重复提交错误分支 mock
  removeAnswerMock = rt.addMock({ method: 'POST', path: '/biz/answer', response: { code: 500, msg: '你已经答过这题了' } })
  answer.chooseOption({ currentTarget: { dataset: { qid: q1.id, value: 'B' } } })
  answer.setData({ 'exercises[1].result': null, 'exercises[1].locked': false, 'exercises[1].note': '', 'exercises[1].selected': 'B' })
  await answer.submitAnswer({ currentTarget: { dataset: { qid: q1.id } } })
  check('重复提交：行内错误并锁定该题', answer.data.exercises[1].note.indexOf('已经答过') >= 0 && answer.data.exercises[1].locked === true, answer.data.exercises[1].note)
  removeAnswerMock()
  answer.switchTab({ currentTarget: { dataset: { tab: 'record' } } })
  check('页签切换：我的记录', answer.data.activeTab === 'record')
  answer.switchTab({ currentTarget: { dataset: { tab: 'wrong' } } })
  check('页签切换：错题本', answer.data.activeTab === 'wrong')

  // ============================================================
  section('5. 在线练习（真实读取 + 作答 mock + 本地进度）')
  const practice = loadPage(rt, 'pages/practice/practice.js')
  await practice.onShow()
  const pid = practice.data.selectedId
  check('练习列表加载成功并自动选中练习（可跨课堂）', practice.data.practices.length > 0 && pid > 0 && practice.data.practicesError === '', JSON.stringify({ n: practice.data.practices.length, pid: pid }))
  check('练习详情加载成功：题目含 optionsList', practice.data.questions.length > 0 && practice.data.detailError === '' && practice.data.questions[0].optionsList.length >= 2)
  check('真实请求 /biz/practice/list、/{id} 均 200', apiOk(rt, 'GET', '/biz/practice/list') && apiOk(rt, 'GET', '/biz/practice/' + pid))
  await practice.toggleStats()
  check('查看统计：真实 /stats 返回参与人数/作答次数/正确率/薄弱题', practice.data.statsVisible === true && practice.data.statsLoading === false && practice.data.statsError === '' &&
    practice.data.stats && typeof practice.data.stats.personCount === 'number' && Array.isArray(practice.data.stats.weak), JSON.stringify(practice.data.stats))
  check('练习统计接口 200', apiOk(rt, 'GET', '/biz/practice/' + pid + '/stats'))

  const pqs = practice.data.questions
  const practicePath = '/biz/practice/' + pid + '/answer'
  let practiceCall = 0
  let removePracticeMock = rt.addMock({
    method: 'POST', path: practicePath,
    response: function (req) {
      practiceCall++
      const body = req.body || {}
      if (practiceCall === 1) return { code: 200, msg: '提交成功', data: { correct: true, rightAnswer: body.chooseOption, analysis: '栈是后进先出的线性表，选 B。' } }
      return { code: 200, msg: '提交成功', data: { correct: false, rightAnswer: 'A', analysis: '快速排序平均时间复杂度为 O(n log n)。' } }
    }
  })
  practice.chooseOption({ currentTarget: { dataset: { eid: pqs[0].exerciseId, value: 'B' } } })
  await practice.submitPractice({ currentTarget: { dataset: { eid: pqs[0].exerciseId } } })
  const prReq1 = lastReq(rt, 'POST', practicePath)
  check('练习提交 body：exerciseId/studentId(=2)/chooseOption', prReq1 && prReq1.data && prReq1.data.exerciseId === pqs[0].exerciseId && prReq1.data.studentId === 2 && prReq1.data.chooseOption === 'B', prReq1 && prReq1.data)
  check('练习题 1 答对：展示正确答案与解析', practice.data.questions[0].result && practice.data.questions[0].result.correct === true && practice.data.questions[0].result.analysis.indexOf('栈') >= 0)
  practice.chooseOption({ currentTarget: { dataset: { eid: pqs[1].exerciseId, value: 'C' } } })
  await practice.submitPractice({ currentTarget: { dataset: { eid: pqs[1].exerciseId } } })
  check('练习题 2 答错：展示正确答案 A 与解析，并进入错题回顾', practice.data.questions[1].result && practice.data.questions[1].result.correct === false &&
    practice.data.questions[1].result.rightAnswer === 'A' && practice.data.questions[1].result.analysis.indexOf('O(n log n)') >= 0 && practice.data.wrongList.length === 1)
  check('进度/得分统计：answered=2、correct=1、正确率 50%', practice.data.progress.answered === 2 && practice.data.progress.correct === 1 && practice.data.progress.rate === 50 && practice.data.progress.total >= 2, JSON.stringify(practice.data.progress))
  let saved = rt.wx.getStorageSync('mp_practice_2_' + pid) || []
  check('本次练习结果已写入本机 Storage（mp_practice_2_<id>）', Array.isArray(saved) && saved.length === 2, saved)
  removePracticeMock()

  // 重新加载详情：本地保存的结果应恢复
  await practice.loadDetail(pid)
  check('重新加载练习详情后，已完成题目与结果从本机恢复', practice.data.questions[0].result && practice.data.questions[0].result.correct === true &&
    practice.data.questions[1].result && practice.data.questions[1].result.correct === false && practice.data.progress.answered === 2 && practice.data.wrongList.length === 1)

  // 已经练过（后端重复提交）mock
  const q2 = practice.data.questions[2]
  if (q2 && !q2.result) {
    removePracticeMock = rt.addMock({ method: 'POST', path: practicePath, response: { code: 500, msg: '你这题已经练过了' } })
    practice.chooseOption({ currentTarget: { dataset: { eid: q2.exerciseId, value: 'A' } } })
    await practice.submitPractice({ currentTarget: { dataset: { eid: q2.exerciseId } } })
    check('重复练习：提示已经练过并锁定题目', practice.data.questions[2].note.indexOf('已经练过') >= 0 && practice.data.questions[2].locked === true)
    removePracticeMock()
  }
  check('重新加载练习详情后统计面板默认收起', practice.data.statsVisible === false)
  await practice.toggleStats()
  check('再次打开统计可重新加载成功', practice.data.statsVisible === true && practice.data.stats && practice.data.statsError === '')
  await practice.toggleStats()
  check('再次点击统计可收起面板', practice.data.statsVisible === false)

  // ============================================================
  section('6. 作业（真实读取新版字段 + 提交 mock）')
  const homework = loadPage(rt, 'pages/homework/homework.js')
  await homework.onShow()
  check('作业列表真实加载成功（当前课堂）', homework.data.items.length > 0 && homework.data.error === '' && homework.data.loading === false, homework.data.error)
  check('真实 /biz/homework/student/list 返回 200 且作业带题干、选项（新版接口）', apiOk(rt, 'GET', '/biz/homework/student/list') &&
    homework.data.items.every(function (h) { return h.optionsKnown === true && h.displayOptions.length >= 2 && h.displayOptions[0].text && h.questionStem }), JSON.stringify(homework.data.items[0] && { o: homework.data.items[0].optionsKnown, s: homework.data.items[0].questionStem }))
  const realHw = homework.data.items[0]
  const realHwCount = homework.data.items.length
  check('真实作业卡片字段：截止时间、满分、状态、提交/得分/评语映射', realHw.deadline && realHw.fullScore && realHw.stateText && 'scoreText' in realHw && 'myComment' in realHw)

  // mock 覆盖列表 + 提交，避免改真实数据
  let hwSubmitted = false
  let hwBody = null
  let removeHwList = rt.addMock({
    method: 'GET', path: '/biz/homework/student/list',
    response: function () {
      return {
        code: 200, msg: '成功', data: [{
          id: 999, classroomId: 1, classroomName: '软件工程', title: '【测试】HTTP 协议', exerciseId: 1,
          questionTitle: 'HTTP 协议默认端口是？', options: 'A.80|B.443|C.8080|D.3306', deadline: '2026-12-31 23:59:00',
          fullScore: 10, attachNote: '测试附件要求', status: 1, overdue: false, submitted: hwSubmitted,
          mine: hwSubmitted ? { chooseOption: 'A', score: 10, comment: '很棒的作答', late: 0, status: 1, submitTime: '2026-12-17 23:10:00', canResubmit: false } : undefined
        }]
      }
    }
  })
  let removeHwSubmit = rt.addMock({
    method: 'POST', path: '/biz/homework/submit',
    response: function (req) {
      hwBody = req.body
      hwSubmitted = true
      return { code: 200, msg: '提交成功，得分 10 分', data: { homeworkId: 999, chooseOption: req.body.chooseOption, score: 10, fullScore: 10, right: true, late: false } }
    }
  })
  await homework.retry()
  check('可提交作业（mock）：展示真实题干与带文字的选项', homework.data.items.length === 1 && homework.data.items[0].canSubmit === true &&
    homework.data.items[0].optionsKnown === true && homework.data.items[0].displayOptions[0].text === '80' && homework.data.items[0].questionStem === 'HTTP 协议默认端口是？')
  homework.chooseOption({ currentTarget: { dataset: { hid: 999, value: 'A' } } })
  check('选择作业答案：selected=A', homework.data.items[0].selected === 'A' && homework.data.choices['999'] === 'A')
  await homework.submitHomework({ currentTarget: { dataset: { hid: 999 } } })
  check('提交作业 body：{homeworkId:999, chooseOption:"A"}', hwBody && hwBody.homeworkId === 999 && hwBody.chooseOption === 'A', hwBody)
  check('提交成功后弹窗提示得分，并重新加载为已提交（已批改/评语）', rt.state.modals.some(function (m) { return m.title.indexOf('提交成功') >= 0 && m.content.indexOf('10') >= 0 }) &&
    homework.data.items[0].submitted === true && homework.data.items[0].scoreText === '10' && homework.data.items[0].myComment === '很棒的作答' && homework.data.items[0].stateText === '已批改',
    JSON.stringify({ modals: rt.state.modals.slice(-2), item: homework.data.items[0] && { sub: homework.data.items[0].submitted, score: homework.data.items[0].scoreText, state: homework.data.items[0].stateText } }))
  removeHwSubmit()
  removeHwList()

  // 403 权限兜底（mock）
  const oldItems = clone(homework.data.items)
  const rm403 = rt.addMock({ method: 'GET', path: '/biz/homework/student/list', response: { code: 403, msg: '没有权限访问该功能' } })
  await homework.retry()
  check('403 时展示无权限错误态而非假数据', homework.data.errorCode === 403 && homework.data.items.length === 0 && homework.data.error.indexOf('权限') >= 0, homework.data.error)
  rm403()
  await homework.retry()
  check('恢复权限后重新加载真实作业列表成功', homework.data.error === '' && homework.data.items.length > 0 && homework.data.items.length === realHwCount, JSON.stringify({ now: homework.data.items.length, real: realHwCount }))

  // ============================================================
  section('7. 我的成绩')
  const grades = loadPage(rt, 'pages/grades/grades.js')
  await grades.onShow()
  check('公示成绩真实加载成功', grades.data.items.length > 0 && grades.data.error === '' && grades.data.loading === false)
  const g0 = grades.data.items[0]
  check('成绩卡片含课堂、公示截止时间、分数、排名、逐题明细', g0.classroomName === '软件工程' && !!g0.endTime && g0.hasScore && g0.hasRank && g0.hasDetails && g0.details.length > 0, JSON.stringify(g0).slice(0, 300))
  check('明细含题目、选择、得分、对错、重复作答标记', g0.details.every(function (d) { return d.title && d.choiceLabel && d.scoreText && typeof d.correct === 'boolean' && 'duplicate' in d }))
  check('真实 /biz/grade/my 200', apiOk(rt, 'GET', '/biz/grade/my'))

  // ============================================================
  section('8. 课堂心情（真实 active + 提交 mock）')
  mark = rt.mark()
  const mood = loadPage(rt, 'pages/mood/mood.js')
  await mood.onShow()
  check('心情 active 真实加载成功（有进行中批次）', mood.data.loading === false && mood.data.batch && mood.data.batch.batchId && mood.data.batch.emojis.length >= 2 && mood.data.error === '', JSON.stringify({ batch: mood.data.batch && mood.data.batch.batchId, err: mood.data.error }))
  check('4 种心情映射正确（开心/平静/困惑/疲惫）', mood.data.batch.emojis.map(function (e) { return e.type + ':' + e.label }).join(',') === 'happy:开心,calm:平静,confused:困惑,tired:疲惫', mood.data.batch.emojis.map(function (e) { return e.type + ':' + e.label }).join(','))
  check('倒计时已启动（剩余时间文本 / 不限时）', mood.data.countdownText.length > 0 && (mood._timer || !mood.data.batch.endAt))
  check('真实 /biz/mood/active 200', apiOk(rt, 'GET', '/biz/mood/active'))
  mood.selectMood({ currentTarget: { dataset: { type: 'happy' } } })
  mood.onReasonInput({ detail: { value: '希望例题再讲慢一点' } })
  check('选择表情与填写理由（<=200 字）', mood.data.selected === 'happy' && mood.data.reason === '希望例题再讲慢一点' && mood.data.reasonLen === mood.data.reason.length)
  let moodSubmittedBody = null
  let removeMoodMock = rt.addMock({
    method: 'POST', path: '/biz/mood/submit',
    response: function (req) { moodSubmittedBody = req.body; return { code: 200, msg: '成功', data: null } }
  })
  await mood.submitMood()
  check('提交心情 body：{batchId, moodType:"happy", reason}', moodSubmittedBody && moodSubmittedBody.batchId === mood.data.batch.batchId && moodSubmittedBody.moodType === 'happy' && moodSubmittedBody.reason === '希望例题再讲慢一点', moodSubmittedBody)
  check('提交成功：进入已提交状态、停止倒计时、本地记住已提交', mood.data.submitted === true && mood.data.submitting === false && !mood._timer && !!rt.wx.getStorageSync('mp_mood_done_' + mood.data.batch.batchId))
  removeMoodMock()
  await mood.submitAgain()
  check('“再填一次”：清除本地标记并重新拉取 active，表单恢复', mood.data.submitted === false && mood.data.selected === '' && mood.data.reason === '' && !!mood.data.batch)
  mood.onUnload()
  check('页面卸载清理倒计时', !mood._timer)

  // 无批次状态（mock active → null）
  const removeNoBatch = rt.addMock({ method: 'GET', path: '/biz/mood/active', response: { code: 200, msg: '成功', data: null } })
  const moodEmpty = loadPage(rt, 'pages/mood/mood.js')
  await moodEmpty.onShow()
  check('无进行中采集时 data.batch=null（页面显示“老师暂时没有发起”）', moodEmpty.data.batch === null && moodEmpty.data.loading === false && moodEmpty.data.error === '')
  removeNoBatch()

  // ============================================================
  section('9. 课件与附件（真实读取 + 筛选 + 下载地址/鉴权 mock）')
  const files = loadPage(rt, 'pages/files/files.js')
  await files.onShow()
  check('文件列表与统计真实加载成功', files.data.rows.length > 0 && files.data.total > 0 && files.data.summary.count > 0 && files.data.error === '')
  check('学生仅看到 classroom 可见文件；类型选项来自实际 MIME', files.data.rows.every(function (f) { return f.visibility === 'classroom' && f.typeLabel && f.sizeLabel }) && files.data.typeOptions.length >= 2, JSON.stringify(files.data.typeOptions))
  const firstFile = files.data.rows[0]
  check('真实请求列表/统计/全量类型统计均 200', apiOk(rt, 'GET', '/biz/file/list') && apiOk(rt, 'GET', '/biz/file/summary'))
  files.setData({ nameInput: '不存在的文件xyz' })
  await files.applySearch()
  check('按文件名搜索无结果：空状态数据（rows=0,total=0）', files.data.filters.name === '不存在的文件xyz' && files.data.rows.length === 0 && files.data.total === 0 && files.data.error === '')
  await files.resetFilters()
  check('重置筛选后恢复列表', files.data.filters.name === '' && files.data.filters.type === '' && files.data.rows.length > 0)
  await files.selectType({ currentTarget: { dataset: { value: firstFile.type } } })
  check('按类型筛选（精确 MIME）成功', files.data.filters.type === firstFile.type && files.data.rows.length > 0 && files.data.rows.every(function (f) { return f.type === firstFile.type }))
  await files.resetFilters()
  await files.onSortChange({ detail: { value: 1 } })
  check('排序切换为“文件大小”', files.data.filters.sortBy === 'size' && files.data.sortLabel === '文件大小')
  await files.resetFilters()

  await files.openDetail({ currentTarget: { dataset: { id: firstFile.id } } })
  check('文件详情真实加载：file + 基本信息', files.data.detailVisible === true && files.data.detail && files.data.detail.file.id === firstFile.id && files.data.detail.file.sizeLabel && files.data.detail.file.uploaderText)
  check('真实 /biz/file/{id} 200', apiOk(rt, 'GET', '/biz/file/' + firstFile.id))
  files.closeDetail()
  check('关闭详情弹层', files.data.detailVisible === false)
  files.openDetail({ currentTarget: { dataset: { id: firstFile.id } } })
  await waitFor(function () { return files.data.detailLoading === false && files.data.detail }, 4000, '文件详情加载')
  files.downloadRow({ currentTarget: { dataset: { id: firstFile.id } } })
  await waitFor(function () { return rt.state.downloads.length > 0 }, 2000, '下载调用')
  const dreq = rt.state.downloads[rt.state.downloads.length - 1]
  check('下载地址 = /biz/file/{id}/download，且带 Authorization: Bearer token', dreq.url.indexOf('/biz/file/' + firstFile.id + '/download') > 0 &&
    dreq.header.Authorization === 'Bearer ' + token, JSON.stringify(dreq))
  await sleep(80)
  const ext = require('../utils/format').extOf(firstFile.name)
  const isImage = ['jpg', 'jpeg', 'png', 'gif', 'webp', 'bmp'].indexOf(ext) >= 0
  const isDoc = ['pdf', 'doc', 'docx', 'xls', 'xlsx', 'ppt', 'pptx'].indexOf(ext) >= 0
  check('下载完成后按类型处理：图片预览 / 文档打开 / 其它保存', isImage ? rt.state.previewed.length > 0 : (isDoc ? rt.state.opened.length > 0 : rt.state.saved.length > 0),
    JSON.stringify({ ext: ext, saved: rt.state.saved.length, opened: rt.state.opened.length, previewed: rt.state.previewed.length }))
  files.noop()

  // ============================================================
  section('10. 消息与待办（真实读取只读验证）')
  mark = rt.mark()
  const realMsg = loadPage(rt, 'pages/messages/messages.js')
  await realMsg.onShow()
  check('真实消息加载：messages 数组（可能有 0 条）、未读为数字、错误为空', Array.isArray(realMsg.data.messages) && typeof realMsg.data.unread === 'number' && realMsg.data.messagesError === '', realMsg.data.messagesError)
  check('真实待办加载：todos 数组、统计 total=done+undone', Array.isArray(realMsg.data.todos) && realMsg.data.todosError === '' && realMsg.data.todoStats.total === realMsg.data.todoStats.done + realMsg.data.todoStats.undone)
  check('真实 GET 消息/未读/待办/统计均 200', ['/biz/message/my', '/biz/message/unread', '/biz/todo/my', '/biz/todo/stats'].every(function (p) { return rt.state.requests.slice(mark).some(function (r) { return r.path === p && r.code === 200 }) }))

  // 完整消息/待办交互：独立内存 mock 运行时（不动真实数据）
  section('11. 消息与待办（内存 mock 完整交互：已读/全读/删除/新增/完成/删除）')
  const rtMsg = createRuntime()
  rtMsg.wx.setStorageSync('mp_token', 'mock-token')
  rtMsg.wx.setStorageSync('mp_user', { userId: 2, userName: 'stu01', nickName: '张三', roles: ['student'], permissions: [] })
  const state = {
    messages: [
      { id: 1, title: '第12周作业提醒', content: '请在 12 月 20 日前提交。', isRead: 0, createTime: '2026-12-08 09:10:00', senderName: '王老师' },
      { id: 3, title: '随堂测成绩已公示', content: '成绩已公示，可在我的成绩里查看。', isRead: 1, createTime: '2026-12-10 11:05:00', senderName: '王老师' },
      { id: 5, title: '课堂考勤提醒', content: '本周考勤已记录。', isRead: 0, createTime: '2026-12-11 11:10:00', senderName: '王老师' }
    ],
    todos: [
      { id: 3, userId: 2, title: '完成第12周作业', content: '需求分析报告', deadline: '2026-12-20 23:59:00', status: 0, createTime: '2026-12-08 10:00:00' },
      { id: 4, userId: 2, title: '复习非功能需求', content: '看第 2 章', deadline: '2026-12-18 20:00:00', status: 1, createTime: '2026-12-08 10:10:00' }
    ],
    nextTodoId: 5
  }
  function ok(data, msg) { return { code: 200, msg: msg || '成功', data: data === undefined ? null : data } }
  rtMsg.addMock({ method: 'GET', path: '/biz/message/my', response: function () { return ok(clone(state.messages).map(function (m) { return { id: m.id, title: m.title, content: m.content, isRead: m.isRead, createTime: m.createTime, senderName: m.senderName } })) } })
  rtMsg.addMock({ method: 'GET', path: '/biz/message/unread', response: function () { return ok(state.messages.filter(function (m) { return m.isRead !== 1 }).length) } })
  rtMsg.addMock({ method: 'PUT', path: '/biz/message/readAll', response: function () { state.messages.forEach(function (m) { m.isRead = 1 }); return ok(null, '全部标记已读') } })
  rtMsg.addMock({ method: 'PUT', path: /^\/biz\/message\/\d+\/read$/, response: function (req) { const id = Number(req.path.split('/')[3]); const m = state.messages.filter(function (x) { return x.id === id })[0]; if (m) m.isRead = 1; return ok(null, '已标记已读') } })
  rtMsg.addMock({ method: 'DELETE', path: /^\/biz\/message\/\d+$/, response: function (req) { const id = Number(req.path.split('/')[3]); state.messages = state.messages.filter(function (x) { return x.id !== id }); return ok(null, '已删除') } })
  rtMsg.addMock({ method: 'GET', path: '/biz/todo/my', response: function () { return ok(clone(state.todos)) } })
  rtMsg.addMock({ method: 'GET', path: '/biz/todo/stats', response: function () { const done = state.todos.filter(function (t) { return t.status === 1 }).length; return ok({ total: state.todos.length, done: done, undone: state.todos.length - done }) } })
  rtMsg.addMock({ method: 'POST', path: '/biz/todo', response: function (req) { const id = state.nextTodoId++; state.todos.push({ id: id, userId: 2, title: req.body.title, content: req.body.content || '', deadline: req.body.deadline || null, status: 0, createTime: '2026-12-17 23:20:00' }); return ok(id, '添加成功') } })
  rtMsg.addMock({ method: 'PUT', path: /^\/biz\/todo\/\d+$/, response: function (req) { const id = Number(req.path.split('/')[3]); const t = state.todos.filter(function (x) { return x.id === id })[0]; if (t) { t.title = req.body.title || t.title; t.content = req.body.content; t.deadline = req.body.deadline; t.status = req.body.status === undefined ? t.status : req.body.status } return ok(null, '保存成功') } })
  rtMsg.addMock({ method: 'DELETE', path: /^\/biz\/todo\/\d+$/, response: function (req) { const id = Number(req.path.split('/')[3]); state.todos = state.todos.filter(function (x) { return x.id !== id }); return ok(null, '已删除') } })

  const msg = loadPage(rtMsg, 'pages/messages/messages.js')
  await msg.onShow()
  check('初始列表：3 条消息 / 2 条未读 / 2 条待办 / 未完成 1 条', msg.data.messages.length === 3 && msg.data.unread === 2 && msg.data.todos.length === 2 && msg.data.todoStats.undone === 1, JSON.stringify({ m: msg.data.messages.length, u: msg.data.unread, t: msg.data.todos.length, st: msg.data.todoStats }))
  check('未读消息卡片展示未读状态；已完成待办展示完成状态', msg.data.messages.filter(function (m) { return !m.isRead }).length === 2 && msg.data.todos.filter(function (t) { return t.done }).length === 1)
  await msg.markReadOne({ currentTarget: { dataset: { id: 1 } } })
  const readReq = lastReq(rtMsg, 'PUT', '/biz/message/1/read')
  check('单条已读：PUT /biz/message/1/read，未读 2→1', readReq && readReq.code === 200 && msg.data.unread === 1 && msg.data.messages.filter(function (m) { return m.id === 1 })[0].isRead === true)
  await msg.markAllRead()
  check('全部已读：未读清零、全部 isRead；PUT /biz/message/readAll', msg.data.unread === 0 && msg.data.messages.every(function (m) { return m.isRead === true }) && lastReq(rtMsg, 'PUT', '/biz/message/readAll').code === 200)
  state.messages[2].isRead = 0
  await msg.refreshMessages(true)
  check('模拟一条未读后刷新，未读=1', msg.data.unread === 1)
  await msg.openMessage({ currentTarget: { dataset: { id: 5 } } })
  check('打开未读消息：详情弹层展示并自动标为已读，未读清零', msg.data.detailVisible === true && msg.data.detailMessage && msg.data.detailMessage.id === 5 && msg.data.detailMessage.isRead === true && msg.data.unread === 0 &&
    state.messages.filter(function (m) { return m.id === 5 })[0].isRead === 1)
  msg.closeDetail()
  check('关闭消息详情弹层', msg.data.detailVisible === false)
  await msg.deleteMessage({ currentTarget: { dataset: { id: 1 } } })
  check('删除消息（确认后 DELETE /biz/message/1）：3→2 条', msg.data.messages.length === 2 && state.messages.length === 2 && !msg.data.messages.some(function (m) { return m.id === 1 }))

  await msg.toggleTodo({ currentTarget: { dataset: { id: 3 } } })
  const toggleReq = lastReq(rtMsg, 'PUT', '/biz/todo/3')
  check('完成待办：PUT /biz/todo/3 回传 title/content/deadline/status 防止被覆盖', toggleReq && toggleReq.data && toggleReq.data.title === '完成第12周作业' &&
    toggleReq.data.content === '需求分析报告' && toggleReq.data.deadline === '2026-12-20 23:59:00' && toggleReq.data.status === 1, toggleReq && toggleReq.data)
  check('完成待办后：该待办 done=true、内容与截止时间仍保留、统计更新', msg.data.todos.filter(function (t) { return t.id === 3 })[0].done === true &&
    msg.data.todos.filter(function (t) { return t.id === 3 })[0].content === '需求分析报告' && msg.data.todos.filter(function (t) { return t.id === 3 })[0].deadlineShort === '12-20 23:59' &&
    msg.data.todoStats.done === 2 && msg.data.todoStats.undone === 0, JSON.stringify(msg.data.todoStats))

  msg.openTodoForm()
  await msg.saveTodo()
  check('新增待办空标题：校验提示且不发请求', msg.data.todoFormError.indexOf('标题') >= 0 && !lastReq(rtMsg, 'POST', '/biz/todo'), msg.data.todoFormError)
  msg.onTodoTitleInput({ detail: { value: '复习第一章' } })
  msg.onTodoContentInput({ detail: { value: '整理笔记' } })
  msg.onDeadlineSwitch({ detail: { value: true } })
  msg.onDateChange({ detail: { value: '2026-12-25' } })
  msg.onTimeChange({ detail: { value: '21:30' } })
  await msg.saveTodo()
  const addReq = lastReq(rtMsg, 'POST', '/biz/todo')
  check('新增待办：POST /biz/todo {title,content,deadline:"2026-12-25 21:30:00"}', addReq && addReq.data && addReq.data.title === '复习第一章' &&
    addReq.data.content === '整理笔记' && addReq.data.deadline === '2026-12-25 21:30:00', addReq && addReq.data)
  check('新增成功后关闭弹层，列表 2→3 条并出现新待办', msg.data.todoFormVisible === false && msg.data.todos.length === 3 && msg.data.todos.some(function (t) { return t.title === '复习第一章' && t.content === '整理笔记' && !t.done }))
  await msg.deleteTodo({ currentTarget: { dataset: { id: 5 } } })
  check('删除待办（确认后 DELETE /biz/todo/5）：3→2 条', msg.data.todos.length === 2 && state.todos.length === 2)
  check('待办统计与真实 mock 状态一致（共 2 / 完成 2 / 未完成 0）', msg.data.todoStats.total === 2 && msg.data.todoStats.done === 2 && msg.data.todoStats.undone === 0)
  msg.switchTab({ currentTarget: { dataset: { tab: 'todos' } } })
  check('页签切换：我的待办', msg.data.activeTab === 'todos')

  // ============================================================
  section('12. 个人中心 + 退出登录（真实读取 + logout mock）')
  await rt.wx.setStorageSync('mp_classroom_code', 'DEMO01') // 保持当前课堂演示数据
  const profile = loadPage(rt, 'pages/profile/profile.js')
  await profile.onShow()
  check('个人中心展示当前学生：张三 / stu01 / student', profile.data.displayName === '张三' && profile.data.user.userName === 'stu01' && profile.data.avatarText === '张')
  check('学习档案来自真实接口：签到、答题数、正确率、未读', profile.data.stats.checkinTotal > 0 && profile.data.stats.answerTotal > 0 && profile.data.stats.rateText.indexOf('%') > 0 && typeof profile.data.stats.unread === 'number' && profile.data.statsError === '', JSON.stringify(profile.data.stats))
  check('服务菜单 6 项（成绩/练习/答题/文件/心情/消息待办），消息角标=未读', profile.data.menus.length === 6 && profile.data.menus.some(function (m) { return m.key === 'messages' && m.badge === String(profile.data.stats.unread) }))
  profile.goMenu({ currentTarget: { dataset: { url: '/pages/grades/grades' } } })
  check('服务入口跳转（navigateTo /pages/grades/grades）', rt.state.nav[rt.state.nav.length - 1].url === '/pages/grades/grades')
  const logoutMock = rt.addMock({ method: 'POST', path: '/logout', response: { code: 200, msg: '退出成功' } })
  const navBeforeLogout = rt.state.nav.length
  await profile.logoutTap()
  check('退出登录：调用 /logout、清除 token/user/当前课堂', logoutMock && rt.state.requests.some(function (r) { return r.path === '/logout' && r.code === 200 }) &&
    !rt.wx.getStorageSync('mp_token') && !rt.wx.getStorageSync('mp_user') && !rt.wx.getStorageSync('mp_classroom_id'))
  check('退出后 reLaunch 到登录页', rt.state.nav.slice(navBeforeLogout).some(function (n) { return n.type === 'reLaunch' && n.url === '/pages/login/login' }))
  logoutMock()

  // ============================================================
  section('13. stu06 演示账号（真实登录 + 空成绩 / 练习入口）')
  const rt06 = createRuntime()
  const login06 = await loginThroughPage(rt06, 'stu06', '123456')
  check('stu06 登录成功（周八）', login06.data.error === '' && rt06.wx.getStorageSync('mp_user').nickName === '周八' && rt06.wx.getStorageSync('mp_user').userId === 7)
  const practice06 = loadPage(rt06, 'pages/practice/practice.js')
  await practice06.onShow()
  check('stu06 可看到练习“数据结构练习一”并加载题目', practice06.data.practices.length > 0 && practice06.data.practices.some(function (p) { return p.name.indexOf('数据结构练习') >= 0 }) && practice06.data.questions.length > 0 && practice06.data.detailError === '')
  const grades06 = loadPage(rt06, 'pages/grades/grades.js')
  await grades06.onShow()
  check('stu06 公示成绩为空：items=[] 且无错误（页面显示“暂无可查看的公示成绩”）', grades06.data.items.length === 0 && grades06.data.error === '' && grades06.data.loaded === true)

  // ============================================================
  section('14. 401 过期回登录页')
  const rt401 = createRuntime()
  rt401.wx.setStorageSync('mp_token', 'expired-invalid-token')
  rt401.wx.setStorageSync('mp_user', { userId: 2, userName: 'stu01', nickName: '张三', roles: ['student'], permissions: [] })
  const expiredHome = loadPage(rt401, 'pages/index/index.js')
  await expiredHome.onShow()
  await waitFor(function () { return rt401.state.nav.some(function (n) { return n.type === 'reLaunch' && n.url.indexOf('/pages/login/login?expired=1') >= 0 }) }, 4000, '401 重定向登录页')
  check('无效 token：触发 401 并 reLaunch 到登录页（带 expired=1）', rt401.state.nav.some(function (n) { return n.type === 'reLaunch' && n.url === '/pages/login/login?expired=1' }))
  check('401 后清除本地 token/user', !rt401.wx.getStorageSync('mp_token') && !rt401.wx.getStorageSync('mp_user'))
  const loginExpired = loadPage(rt401, 'pages/login/login.js')
  const oldToken = rt401.wx.getStorageSync('mp_token')
  await loginExpired.onLoad({ expired: '1' })
  check('登录页 expired 提示“登录已过期，请重新登录”', loginExpired.data.error === '登录已过期，请重新登录' && !oldToken)

  // ============================================================
  const failed = results.filter(function (r) { return !r.ok })
  console.log('\n==================================================')
  console.log('运行时自测：' + (results.length - failed.length) + ' / ' + results.length + ' 项通过')
  if (failed.length) {
    console.error('失败项：')
    failed.forEach(function (f) { console.error('  ✗ [' + f.section + '] ' + f.name) })
    process.exit(1)
  }
  console.log('✓ 页面运行时自测全部通过（真实读取 + 写操作 mock，未修改演示数据）')
}

main().catch(function (err) {
  console.error('\n运行时自测异常：' + (err && err.stack || err))
  if (results.length) {
    const failed = results.filter(function (r) { return !r.ok })
    console.error('已执行 ' + results.length + ' 项，失败 ' + failed.length + ' 项')
  }
  process.exit(1)
})
