/**
 * 统一请求封装（wx.request → Promise）。
 *
 * 约定：
 * - baseURL + path；自动带 Authorization: Bearer <token>（登录接口 auth:false）
 * - HTTP 200 且业务 code=200 视为成功，resolve 整个响应体（{ code, msg, data }）
 * - 业务 code 非 200 / HTTP 非 2xx 统一 reject(Error)，Error 上带 code、body
 * - 未传 silent 时自动 toast 错误信息；页面需要行内错误提示时传 silent:true
 * - 401（HTTP 状态或业务 code）→ 清除登录态并回登录页（noRedirect:true 时除外）
 * - 403 → 友好权限提示（不跳转，页面显示无权限状态）
 */
const config = require('./config')
const session = require('./session')

const DEFAULT_TIMEOUT = 15000
let redirecting = false

function resetAuthRedirect() {
  redirecting = false
}

function makeError(message, code, body) {
  const err = new Error(message || '请求失败')
  err.code = code
  err.body = body || null
  return err
}

function showToast(message) {
  if (!message) return
  wx.showToast({ title: String(message).slice(0, 40), icon: 'none', duration: 2300 })
}

/** 401 统一处理：清登录态，回登录页并带过期提示 */
function redirectToLogin() {
  if (redirecting) return
  redirecting = true
  session.clearAuth()
  wx.reLaunch({
    url: '/pages/login/login?expired=1',
    fail() {
      redirecting = false
    }
  })
}

function buildUrl(url, params) {
  let full = /^https?:\/\//i.test(url) ? url : config.BASE_URL + url
  if (params && typeof params === 'object') {
    const parts = []
    Object.keys(params).forEach(function (key) {
      const value = params[key]
      if (value === undefined || value === null || value === '') return
      parts.push(encodeURIComponent(key) + '=' + encodeURIComponent(value))
    })
    if (parts.length) full += (full.indexOf('?') >= 0 ? '&' : '?') + parts.join('&')
  }
  return full
}

function request(options) {
  options = options || {}
  const method = String(options.method || 'GET').toUpperCase()
  const isGet = method === 'GET'
  const url = buildUrl(options.url, isGet ? options.params : null)
  const header = Object.assign({ 'Content-Type': 'application/json' }, options.header || {})
  if (options.auth !== false) {
    const token = session.getToken()
    if (token) header.Authorization = 'Bearer ' + token
  }
  return new Promise(function (resolve, reject) {
    wx.request({
      url: url,
      method: method,
      data: isGet ? undefined : (options.data === undefined ? {} : options.data),
      header: header,
      timeout: options.timeout || DEFAULT_TIMEOUT,
      success(res) {
        const status = res.statusCode || 0
        let body = res.data
        if (typeof body === 'string') {
          const text = body
          try {
            body = JSON.parse(text)
          } catch (e) {
            body = { code: status, msg: text }
          }
        }
        const code = body && typeof body === 'object' ? body.code : undefined
        const serverMsg = body && typeof body === 'object' && body.msg ? String(body.msg) : ''

        if (status === 401 || code === 401) {
          if (!options.noRedirect) redirectToLogin()
          reject(makeError(serverMsg || '登录已过期，请重新登录', 401, body))
          return
        }
        if (status === 403 || code === 403) {
          const message = serverMsg || '没有权限访问该功能'
          if (!options.silent) showToast(message)
          reject(makeError(message, 403, body))
          return
        }
        if (status < 200 || status >= 300) {
          const message = serverMsg || ('请求失败（HTTP ' + status + '）')
          if (!options.silent) showToast(message)
          reject(makeError(message, status, body))
          return
        }
        if (typeof code === 'number' && code !== 200) {
          const message = serverMsg || '操作失败'
          if (!options.silent) showToast(message)
          reject(makeError(message, code, body))
          return
        }
        resolve(body)
      },
      fail() {
        const message = '网络连接失败，请确认后端服务已启动'
        if (!options.silent) showToast(message)
        reject(makeError(message, 0, null))
      }
    })
  })
}

function get(url, params, opts) {
  return request(Object.assign({}, opts || {}, { url: url, method: 'GET', params: params }))
}

function post(url, data, opts) {
  return request(Object.assign({}, opts || {}, { url: url, method: 'POST', data: data }))
}

function put(url, data, opts) {
  return request(Object.assign({}, opts || {}, { url: url, method: 'PUT', data: data }))
}

function del(url, params, opts) {
  return request(Object.assign({}, opts || {}, { url: url, method: 'DELETE', params: params }))
}

module.exports = {
  request,
  get,
  post,
  put,
  del,
  resetAuthRedirect,
  redirectToLogin,
  showToast
}
