
const config = require('./config')

const KEYS = {
  TOKEN: 'mp_token',
  USER: 'mp_user',
  CLASSROOM_ID: 'mp_classroom_id',
  CLASSROOM_NAME: 'mp_classroom_name',
  CLASSROOM_CODE: 'mp_classroom_code'
}

function read(key, fallback) {
  try {
    const value = wx.getStorageSync(key)
    if (value === '' || value === undefined || value === null) return fallback
    return value
  } catch (e) {
    return fallback
  }
}

function getToken() {
  return read(KEYS.TOKEN, '') || ''
}

function setToken(token) {
  if (token) wx.setStorageSync(KEYS.TOKEN, token)
  else wx.removeStorageSync(KEYS.TOKEN)
}

function getUser() {
  const user = read(KEYS.USER, null)
  return user && typeof user === 'object' ? user : null
}

function setUser(user) {
  if (user) wx.setStorageSync(KEYS.USER, user)
  else wx.removeStorageSync(KEYS.USER)
}


function clearAuth() {
  wx.removeStorageSync(KEYS.TOKEN)
  wx.removeStorageSync(KEYS.USER)
}


function clearSession() {
  clearAuth()
  clearClassroom()
}

function clearClassroom() {
  wx.removeStorageSync(KEYS.CLASSROOM_ID)
  wx.removeStorageSync(KEYS.CLASSROOM_NAME)
  wx.removeStorageSync(KEYS.CLASSROOM_CODE)
}


function getCurrentClassroom() {
  const storedId = Number(read(KEYS.CLASSROOM_ID, 0)) || 0
  const id = storedId || config.DEFAULT_CLASSROOM.id
  const storedName = read(KEYS.CLASSROOM_NAME, '')
  const name = storedName || (id === config.DEFAULT_CLASSROOM.id
    ? config.DEFAULT_CLASSROOM.name
    : '课堂 #' + id)
  let code = read(KEYS.CLASSROOM_CODE, '')
  if (!code && id === config.DEFAULT_CLASSROOM.id) code = config.DEFAULT_CLASSROOM.code
  return { id, name, code: code || '' }
}


function setCurrentClassroom(classroom) {
  if (!classroom) return
  const id = Number(classroom.id != null ? classroom.id : classroom.classroomId)
  if (!id) return
  const previous = getCurrentClassroom()
  const fallbackName = id === config.DEFAULT_CLASSROOM.id
    ? config.DEFAULT_CLASSROOM.name
    : '课堂 #' + id
  const name = classroom.name || classroom.classroomName || (id === previous.id ? previous.name : fallbackName)
  let code = classroom.code || classroom.classroomCode || ''
  if (!code) {
    if (id === previous.id) code = previous.code || ''
    else if (id === config.DEFAULT_CLASSROOM.id) code = config.DEFAULT_CLASSROOM.code
  }
  wx.setStorageSync(KEYS.CLASSROOM_ID, id)
  wx.setStorageSync(KEYS.CLASSROOM_NAME, name)
  if (code) wx.setStorageSync(KEYS.CLASSROOM_CODE, code)
  else wx.removeStorageSync(KEYS.CLASSROOM_CODE)
}

function getStudentId() {
  const user = getUser()
  return Number(user && user.userId) || 0
}

function isStudent() {
  const user = getUser()
  return !!(user && Array.isArray(user.roles) && user.roles.indexOf('student') >= 0)
}

module.exports = {
  KEYS,
  getToken,
  setToken,
  getUser,
  setUser,
  clearAuth,
  clearSession,
  clearClassroom,
  getCurrentClassroom,
  setCurrentClassroom,
  getStudentId,
  isStudent
}
