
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
    if (token) header.token = token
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
