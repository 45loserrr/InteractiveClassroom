import axios from 'axios'
import { ElMessage } from 'element-plus'
import { clearAuth, getToken, goToLogin } from '@/utils/auth'

const http = axios.create({
  baseURL: '',
  timeout: 30000
})

let authNoticeAt = 0

function handleUnauthorized(message) {
  clearAuth()
  const now = Date.now()
  if (now - authNoticeAt > 1500) {
    authNoticeAt = now
    ElMessage.error(message && message !== '请先登录' ? message : '登录已失效，请重新登录')
  }
  goToLogin()
}

function createApiError(body, fallbackMessage, code) {
  const error = new Error((body && body.msg) || fallbackMessage || '请求失败')
  error.code = (body && body.code) ?? code
  error.data = body && body.data !== undefined ? body.data : null
  return error
}

http.interceptors.request.use((config) => {
  const token = getToken()
  if (token) {
    config.headers.token = token
  }
  return config
})

http.interceptors.response.use(
  (response) => {
    const body = response.data
    if (body && typeof body === 'object' && Object.prototype.hasOwnProperty.call(body, 'code')) {
      if (body.code === 200) {
        return body
      }
      if (body.code === 401) {
        handleUnauthorized(body.msg)
      } else {
        ElMessage.error(body.msg || '请求失败')
      }
      return Promise.reject(createApiError(body))
    }
    return body
  },
  (error) => {
    const response = error.response
    const body = response && response.data
    const code = body && typeof body === 'object' ? body.code : undefined
    if ((response && response.status === 401) || code === 401) {
      handleUnauthorized(body && body.msg)
      return Promise.reject(createApiError(body, '登录已失效，请重新登录', 401))
    }
    let message = (body && body.msg) || ''
    if (!message) {
      if (error.code === 'ECONNABORTED') {
        message = '请求超时，请稍后重试'
      } else if (response) {
        message = `请求失败（${response.status}）`
      } else {
        message = '网络异常，请检查网络后重试'
      }
    }
    ElMessage.error(message)
    const apiError = createApiError(body, message)
    apiError.status = response && response.status
    return Promise.reject(apiError)
  }
)

function filenameFromDisposition(disposition) {
  if (!disposition) {
    return ''
  }
  const encoded = disposition.match(/filename\*=UTF-8''([^;]+)/i)
  if (encoded) {
    try {
      return decodeURIComponent(encoded[1])
    } catch (error) {
      return encoded[1]
    }
  }
  const plain = disposition.match(/filename="?([^";]+)"?/i)
  return plain ? plain[1] : ''
}

export async function download(path, filename) {
  const headers = {}
  const token = getToken()
  if (token) {
    headers.token = token
  }
  const response = await fetch(path, { headers })
  const contentType = response.headers.get('content-type') || ''
  if (!response.ok || contentType.indexOf('application/json') >= 0) {
    const body = await response.json().catch(() => null)
    if (response.status === 401 || (body && body.code === 401)) {
      handleUnauthorized(body && body.msg)
    } else {
      ElMessage.error((body && body.msg) || `下载失败（${response.status}）`)
    }
    const error = new Error((body && body.msg) || `下载失败（${response.status}）`)
    error.code = (body && body.code) ?? response.status
    throw error
  }
  const blob = await response.blob()
  const name = filename || filenameFromDisposition(response.headers.get('content-disposition')) ||
    decodeURIComponent(path.split('?')[0].split('/').filter(Boolean).pop() || 'download')
  const url = URL.createObjectURL(blob)
  const link = document.createElement('a')
  link.href = url
  link.download = name
  document.body.appendChild(link)
  link.click()
  link.remove()
  window.setTimeout(() => {
    URL.revokeObjectURL(url)
  }, 1000)
  return { filename: name, size: blob.size }
}

export function request(config) {
  return http.request(config)
}

export function get(url, params) {
  return http.get(url, { params })
}

export function post(url, data) {
  return http.post(url, data)
}

export function put(url, data) {
  return http.put(url, data)
}

export function del(url, data) {
  return http.delete(url, { data })
}

export default http
