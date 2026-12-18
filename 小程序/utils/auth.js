
const api = require('./api')
const session = require('./session')

function normalizeUser(data) {
  const d = data || {}
  const role = d.role || ''
  return {
    userId: Number(d.id) || 0,
    userName: d.username || '',
    nickName: d.realName || d.username || '',
    realName: d.realName || d.username || '',
    roles: role === 'student' ? ['student'] : (role ? [role] : []),
    permissions: []
  }
}

async function loginAsStudent(username, password) {
  const res = await api.login(username, password)
  const data = res && res.data
  if (!res || res.code !== 200 || !data || !data.token) {
    const err = new Error((res && res.msg) || '登录失败，请检查账号和密码')
    err.code = res && res.code
    throw err
  }
  const user = normalizeUser(data)
  if (user.roles.indexOf('student') < 0) {
    const err = new Error('仅学生账号可使用学生端小程序，教师请使用 PC 网页端')
    err.code = 403
    throw err
  }
  if (!user.userId) {
    const err = new Error('未能获取当前学生信息，请重新登录')
    throw err
  }
  session.setToken(data.token)
  session.setUser(user)
  return user
}


async function restoreSession() {
  if (!session.getToken()) return null
  const user = session.getUser()
  if (!user || !user.userId) {
    session.clearAuth()
    return null
  }
  try {
    const res = await api.myCheckinStats({ silent: true, noRedirect: true })
    if (res && res.code === 200) return user
    throw new Error((res && res.msg) || '登录状态已失效，请重新登录')
  } catch (e) {
    session.clearAuth()
    throw e
  }
}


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

async function logout() {
  try {
    await api.logout({ silent: true, noRedirect: true })
  } catch (e) {
  }
  session.clearAuth()
}

module.exports = {
  loginAsStudent,
  restoreSession,
  ensureAuth,
  logout
}
