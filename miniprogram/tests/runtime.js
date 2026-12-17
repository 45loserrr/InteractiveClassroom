/**
 * 无微信开发者工具时的轻量页面运行时（仅供 Node 自测，不进小程序包）：
 * - 模拟 wx.* / Page() / App() / getApp()，wx.request 走真实 http://127.0.0.1:8081（也可用 addMock 拦截）
 * - 加载 pages/**.js 后可直接调用 onLoad/onShow/页面方法，检查 data 与发往后端的请求
 * - Storage 是内存实现，不会动浏览器/小程序真实存储
 */
const path = require('path')
const ROOT = path.resolve(__dirname, '..')

function sleep(ms) {
  return new Promise(function (resolve) { setTimeout(resolve, ms) })
}

function clone(value) {
  if (value === undefined) return undefined
  return JSON.parse(JSON.stringify(value))
}

function pathOf(url) {
  return String(url || '').replace(/^https?:\/\/[^/]+/i, '').split('?')[0]
}

function setByPath(target, key, value) {
  const tokens = String(key).replace(/\[(\d+)\]/g, '.$1').split('.').filter(function (t) { return t !== '' })
  let current = target
  for (let i = 0; i < tokens.length - 1; i++) {
    const token = tokens[i]
    if (current[token] === undefined || current[token] === null) {
      current[token] = /^\d+$/.test(tokens[i + 1]) ? [] : {}
    }
    current = current[token]
  }
  current[tokens[tokens.length - 1]] = value
}

function createRuntime(options) {
  options = options || {}
  const memStorage = Object.create(null)
  const state = {
    requests: [],
    mocks: [],
    toasts: [],
    modals: [],
    nav: [],
    clipboard: [],
    downloads: [],
    opened: [],
    saved: [],
    previewed: [],
    stopRefresh: 0,
    downloadFail: false,
    modalConfirm: true
  }

  function recordResponse(entry, statusCode, body) {
    entry.status = statusCode
    entry.code = body && typeof body === 'object' ? body.code : undefined
    entry.msg = body && typeof body === 'object' ? body.msg : undefined
    entry.response = clone(body)
  }

  function findMock(method, pathname, body) {
    for (let i = state.mocks.length - 1; i >= 0; i--) {
      const rule = state.mocks[i]
      if (rule.method && rule.method.toUpperCase() !== method) continue
      let matched = false
      if (rule.path instanceof RegExp) matched = rule.path.test(pathname)
      else matched = rule.path === pathname
      if (!matched) continue
      if (rule.times !== undefined) {
        if (rule.times <= 0) continue
        rule.times--
      }
      return rule
    }
    return null
  }

  const wx = {
    getStorageSync(key) {
      return Object.prototype.hasOwnProperty.call(memStorage, key) ? clone(memStorage[key]) : ''
    },
    setStorageSync(key, value) {
      memStorage[key] = clone(value)
    },
    removeStorageSync(key) {
      delete memStorage[key]
    },
    request(opts) {
      opts = opts || {}
      const method = String(opts.method || 'GET').toUpperCase()
      const url = String(opts.url || '')
      const pathname = pathOf(url)
      const entry = {
        method: method,
        url: url,
        path: pathname,
        data: clone(opts.data),
        header: Object.assign({}, opts.header || {}),
        status: null,
        code: null,
        mocked: false
      }
      state.requests.push(entry)
      const rule = findMock(method, pathname, opts.data)
      if (rule) {
        entry.mocked = true
        setTimeout(function () {
          let body
          try {
            body = typeof rule.response === 'function'
              ? rule.response({ method: method, path: pathname, url: url, body: clone(opts.data), headers: opts.header || {} })
              : clone(rule.response)
          } catch (e) {
            body = { code: 500, msg: 'mock error: ' + e.message }
          }
          const status = rule.statusCode || 200
          recordResponse(entry, status, body)
          if (opts.success) opts.success({ statusCode: status, data: clone(body), header: {} })
        }, rule.delay || 0)
        return
      }
      const headers = Object.assign({}, opts.header || {})
      const init = { method: method, headers: headers }
      if (method !== 'GET' && opts.data !== undefined) {
        init.body = typeof opts.data === 'string' ? opts.data : JSON.stringify(opts.data)
      }
      fetch(url, init).then(function (res) {
        return res.text().then(function (text) {
          let body = text
          try { body = text ? JSON.parse(text) : '' } catch (e) { /* keep text */ }
          recordResponse(entry, res.status, body)
          if (opts.success) opts.success({ statusCode: res.status, data: body, header: {} })
        })
      }).catch(function (err) {
        entry.error = String(err && err.message || err)
        if (opts.fail) opts.fail({ errMsg: entry.error })
      })
    },
    showToast(opts) {
      state.toasts.push(opts && opts.title)
      if (opts && opts.success) opts.success()
    },
    showModal(opts) {
      state.modals.push({ title: opts && opts.title, content: opts && opts.content })
      const confirm = state.modalConfirm
      setTimeout(function () {
        if (opts && opts.success) opts.success({ confirm: confirm, cancel: !confirm })
      }, 0)
    },
    showLoading() {},
    hideLoading() {},
    navigateTo(opts) {
      state.nav.push({ type: 'navigateTo', url: opts.url })
      if (opts.success) opts.success()
    },
    switchTab(opts) {
      state.nav.push({ type: 'switchTab', url: opts.url })
      if (opts.success) opts.success()
    },
    reLaunch(opts) {
      state.nav.push({ type: 'reLaunch', url: opts.url })
      if (opts.success) opts.success()
    },
    redirectTo(opts) {
      state.nav.push({ type: 'redirectTo', url: opts.url })
      if (opts.success) opts.success()
    },
    setClipboardData(opts) {
      state.clipboard.push(opts.data)
      if (opts.success) opts.success()
    },
    stopPullDownRefresh() {
      state.stopRefresh++
    },
    downloadFile(opts) {
      state.downloads.push({ url: opts.url, header: Object.assign({}, opts.header || {}) })
      setTimeout(function () {
        if (state.downloadFail) {
          if (opts.fail) opts.fail({ errMsg: 'mock download fail' })
        } else {
          if (opts.success) opts.success({ statusCode: 200, tempFilePath: 'wxfile://tmp/mock-download.bin' })
        }
      }, 0)
    },
    saveFile(opts) {
      state.saved.push(opts.tempFilePath)
      setTimeout(function () {
        if (opts.success) opts.success({ savedFilePath: 'wxfile://store/mock-saved.bin' })
      }, 0)
    },
    openDocument(opts) {
      state.opened.push(opts.filePath)
      if (opts.success) opts.success()
    },
    previewImage(opts) {
      state.previewed.push(opts.current)
      if (opts.success) opts.success()
    }
  }

  global.wx = wx
  global.getApp = function () {
    return { globalData: { token: '', userInfo: null } }
  }
  global.App = function () {}

  function addMock(rule) {
    state.mocks.push(rule)
    return function remove() {
      const idx = state.mocks.indexOf(rule)
      if (idx >= 0) state.mocks.splice(idx, 1)
    }
  }

  function clearMocks() {
    state.mocks = []
  }

  function mark() {
    return state.requests.length
  }

  function since(markIndex) {
    return state.requests.slice(markIndex)
  }

  function loadPage(relPath) {
    const full = path.resolve(ROOT, relPath)
    delete require.cache[require.resolve(full)]
    let captured = null
    global.Page = function (cfg) { captured = cfg }
    require(full)
    if (!captured) throw new Error('Page() was not called by ' + relPath)
    const page = {}
    Object.keys(captured).forEach(function (key) {
      if (key !== 'data') page[key] = captured[key]
    })
    page.data = clone(captured.data || {})
    page.__runtime = runtime
    page.setData = function (patch, callback) {
      Object.keys(patch || {}).forEach(function (key) {
        setByPath(page.data, key, clone(patch[key]))
      })
      if (callback) callback()
    }
    return page
  }

  const runtime = {
    state: state,
    storage: memStorage,
    wx: wx,
    addMock: addMock,
    clearMocks: clearMocks,
    mark: mark,
    since: since,
    loadPage: loadPage,
    sleep: sleep
  }
  return runtime
}

async function waitFor(predicate, timeoutMs, label) {
  const started = Date.now()
  const limit = timeoutMs || 5000
  while (Date.now() - started < limit) {
    if (predicate()) return true
    await sleep(25)
  }
  throw new Error('waitFor timeout: ' + (label || 'condition'))
}

function loadPage(runtime, relPath) {
  global.wx = runtime.wx
  return runtime.loadPage(relPath)
}

module.exports = {
  ROOT,
  sleep,
  clone,
  createRuntime,
  loadPage,
  waitFor
}
