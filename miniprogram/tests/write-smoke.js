#!/usr/bin/env node
/**
 * 真实后端“最小写入 + 自清理”联调（仅动学生自己的待办）：
 * 验证最容易踩坑的 PUT /biz/todo/{id} 必须回传 content/deadline，否则会被清空。
 * 流程：创建一条 [小程序自测] 待办 → 标记完成 → 校验内容/截止时间未丢 → 标记未完成 → 删除。
 * 结束后数据库恢复（仅自增 id 前进）；不重置数据库、不改其它演示数据。
 * 另外用不存在的课堂口令验证 /biz/checkin、/biz/member/join 对学生的权限与路由可用（无写入）。
 *
 * 运行：node tests/write-smoke.js
 */
const config = require('../utils/config')
const BASE = config.BASE_URL
const results = []
let failed = 0

function check(name, condition, detail) {
  results.push(!!condition)
  if (!condition) failed++
  console.log((condition ? '  ✓ ' : '  ✗ ') + name + (condition || detail === undefined ? '' : ' — ' + JSON.stringify(detail)))
}

async function call(token, method, pathname, body) {
  const headers = {}
  if (token) headers.Authorization = 'Bearer ' + token
  if (body !== undefined) headers['Content-Type'] = 'application/json'
  const res = await fetch(BASE + pathname, {
    method: method,
    headers: headers,
    body: body !== undefined ? JSON.stringify(body) : undefined,
    signal: AbortSignal.timeout(15000)
  })
  const text = await res.text()
  let json = null
  try { json = JSON.parse(text) } catch (e) { json = { raw: text } }
  return { status: res.status, body: json }
}

async function main() {
  console.log('后端：' + BASE)
  const login = await call(null, 'POST', '/login', { username: 'stu01', password: '123456' })
  const token = login.body && login.body.token
  if (!token) throw new Error('stu01 登录失败：' + JSON.stringify(login.body).slice(0, 200))

  // 1) 不存在的口令：验证学生有权限调用签到/入课接口（不会写数据）
  console.log('\n[权限/路由] 不存在的口令（无写入）：')
  for (const item of [
    { path: '/biz/checkin', label: 'POST /biz/checkin' },
    { path: '/biz/member/join', label: 'POST /biz/member/join' }
  ]) {
    const r = await call(token, 'POST', item.path, { code: 'ZZZZZZ' })
    check(item.label + ' 学生可调用（非 401/403，返回业务错误提示）', r.status === 200 && r.body && r.body.code !== 401 && r.body.code !== 403 && r.body.code !== 200 && !!r.body.msg,
      { status: r.status, body: r.body })
  }

  // 2) 待办：创建 → 完成 → 校验字段 → 未完成 → 删除
  console.log('\n[待办写入自清理] 验证 PUT 回传字段：')
  const title = '[小程序自测] 待办联调（自动清理）'
  const content = '验证完成待办时保留内容与截止时间'
  const deadline = '2026-12-25 21:30:00'
  let createdId = null
  let beforeIds = []
  try {
    const before = await call(token, 'GET', '/biz/todo/my')
    beforeIds = (before.body.data || []).map(function (t) { return t.id })
    const create = await call(token, 'POST', '/biz/todo', { title: title, content: content, deadline: deadline })
    createdId = create.body && create.body.data
    check('POST /biz/todo 创建成功并返回新 id', create.body && create.body.code === 200 && typeof createdId === 'number', create.body)
    if (!createdId) return

    const afterCreate = await call(token, 'GET', '/biz/todo/my')
    const created = (afterCreate.body.data || []).filter(function (t) { return t.id === createdId })[0]
    check('新建待办落库：标题/内容/截止时间/状态=0 正确', created && created.title === title && created.content === content &&
      created.deadline === deadline && created.status === 0, created)

    const complete = await call(token, 'PUT', '/biz/todo/' + createdId, { title: title, content: content, deadline: deadline, status: 1 })
    check('PUT /biz/todo/{id} 标记完成成功', complete.body && complete.body.code === 200, complete.body)
    const afterComplete = await call(token, 'GET', '/biz/todo/my')
    const done = (afterComplete.body.data || []).filter(function (t) { return t.id === createdId })[0]
    check('标记完成后：status=1，content/deadline 未被清空（关键回归点）', done && done.status === 1 && done.content === content && done.deadline === deadline, done)

    const undo = await call(token, 'PUT', '/biz/todo/' + createdId, { title: title, content: content, deadline: deadline, status: 0 })
    const afterUndo = await call(token, 'GET', '/biz/todo/my')
    const undone = (afterUndo.body.data || []).filter(function (t) { return t.id === createdId })[0]
    check('再次 PUT 标记未完成成功且字段仍保留', undo.body && undo.body.code === 200 && undone && undone.status === 0 &&
      undone.content === content && undone.deadline === deadline, undone)
  } finally {
    if (createdId != null) {
      const del = await call(token, 'DELETE', '/biz/todo/' + createdId)
      const after = await call(token, 'GET', '/biz/todo/my')
      const ids = (after.body.data || []).map(function (t) { return t.id })
      check('DELETE /biz/todo/{id} 自清理成功，列表恢复', del.body && del.body.code === 200 && ids.indexOf(createdId) < 0 && beforeIds.every(function (id) { return ids.indexOf(id) >= 0 }), { del: del.body, ids: ids, beforeIds: beforeIds })
    }
  }
}

main().then(function () {
  console.log('\n写入联调：' + (results.length - failed) + ' / ' + results.length + ' 项通过')
  if (failed) {
    console.error('写入联调失败 ' + failed + ' 项')
    process.exit(1)
  }
  console.log('✓ 真实写入自清理联调通过（待办已删除，演示数据无残留）')
}).catch(function (err) {
  console.error('\n写入联调异常：' + (err && err.stack || err))
  process.exit(1)
})
