/**
 * 学生端登录态流程：
 * 1) POST /login { username, password } → token（仅账号密码，无需图形验证码）
 * 2) GET /getInfo → user / roles / permissions，仅允许包含 student 角色的账号
 * 3) token、学生信息写入 Storage；后续 /biz 请求自动带 Bearer token
 */
const api = require('./api')
const session = require('./session')

function normalizeUser(info) {
  const u = (info && info.user) || {}
  const roles = Array.isArray(info && info.roles) ? info.roles : []
  const permissions = Array.isArray(info && info.permissions) ? info.permissions : []
  return {
    userId: Number(u.userId) || 0,
    userName: u.userName || '',
    nickName: u.nickName || u.userName || '',
    email: u.email || '',
    phone: u.phonenumber || '',
    deptName: (u.dept && u.dept.deptName) || '',
    roles: roles,
    permissions: permissions
  }
}

async function fetchAndSaveUser() {
  const info = await api.getInfo()
  const user = normalizeUser(info)
  if (user.roles.indexOf('student') < 0) {
    const err = new Error('仅学生账号可使用学生端小程序，教师请使用 PC 网页端')
    err.code = 403
    throw err
  }
  if (!user.userId) {
    throw new Error('未能获取当前学生信息，请重新登录')
  }
  session.setUser(user)
  return user
}

async function loginAsStudent(username, password) {
  const res = await api.login(username, password)
  if (!res || !res.token) {
    const err = new Error((res && res.msg) || '登录失败，请检查账号和密码')
    err.code = res && res.code
    throw err
  }
  session.setToken(res.token)
  try {
    return await fetchAndSaveUser()
  } catch (e) {
    session.clearAuth()
    throw e
  }
}

/** 启动/进入登录页时校验已存 token 是否仍有效 */
async function restoreSession() {
  if (!session.getToken()) return null
  try {
    return await fetchAndSaveUser()
  } catch (e) {
    session.clearAuth()
    throw e
  }
}

/** 页面守卫：无 token / 非学生 → 回登录页（返回 false 供页面提前 return） */
function ensureAuth() {
  const token = session.getToken()
  const user = session.getUser()
  const isStudent = !!(user && Array.isArray(user.roles) && user.roles.indexOf('student') >= 0)
  if (!token || !user || !isStudent) {
    session.clearAuth()
    wx.reLaunch({ url: '/pages/login/login' })
    return false
  }
  return true
}

/** 退出登录：尽量通知后端注销 token，无论成功失败都清本地会话（含当前课堂） */
async function logout() {
  try {
    if (session.getToken()) await api.logout()
  } catch (e) {
    // 后端不可用或 token 已失效时仍然退出本地登录态
  } finally {
    session.clearSession()
  }
}

module.exports = {
  normalizeUser,
  loginAsStudent,
  restoreSession,
  ensureAuth,
  logout
}
