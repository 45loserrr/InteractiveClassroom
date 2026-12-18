import { ElMessage } from 'element-plus'
import { get } from '@/api/http'
import { getToken, logout } from '@/utils/auth'
import { escapeHtml } from '@/utils/format'

export function url(path, params = {}) {
  const query = new URLSearchParams()
  for (const [key, value] of Object.entries(params)) {
    if (value !== '' && value != null) query.set(key, value)
  }
  const text = query.toString()
  return text ? path + '?' + text : path
}

function saveBlob(blob, name) {
  const link = document.createElement('a')
  link.href = URL.createObjectURL(blob)
  link.download = name
  link.click()
  window.setTimeout(() => URL.revokeObjectURL(link.href), 1000)
}

function csvCell(value) {
  let text = String(value ?? '')
  if (typeof value !== 'number' && /^[\s]*[=+\-@\t\r]/.test(text)) text = "'" + text
  return '"' + text.replace(/"/g, '""') + '"'
}

export function csv(filename, headings, rows) {
  const text = [headings, ...rows].map(row => row.map(csvCell).join(',')).join('\r\n')
  saveBlob(new Blob(['\uFEFF', text], { type: 'text/csv;charset=utf-8' }), filename)
}

export function htmlTable(headings, rows) {
  return '<table class="table"><thead><tr>' +
    headings.map(value => '<th scope="col">' + escapeHtml(value) + '</th>').join('') +
    '</tr></thead><tbody>' +
    rows.map(row => '<tr>' + row.map(value => '<td>' + escapeHtml(value) + '</td>').join('') + '</tr>').join('') +
    '</tbody></table>'
}

export async function allRows(path, filters) {
  const rows = []
  for (let page = 1; ; page++) {
    let result
    try {
      result = await get(url(path, { ...filters, page, pageSize: 100 }))
    } catch (error) {
      return null
    }
    rows.push(...result.data.rows)
    if (!result.data.rows.length || rows.length >= result.data.total) return rows
  }
}

export async function transfer(path, method, body) {
  try {
    const headers = {}
    const token = getToken()
    if (token) headers.token = token
    const response = await fetch(path, { method, body, headers })
    const contentType = response.headers.get('Content-Type') || ''
    const result = contentType.includes('application/json') ? await response.json() : {}
    const code = result.code || response.status
    if (code === 401) {
      ElMessage.error(result.msg || '登录已失效，请重新登录')
      logout()
    }
    const msg = code === 413 ? '文件超过服务端允许的大小' :
      (result.msg || result.message || '传输失败，请重试')
    return { ...result, code, msg }
  } catch (error) {
    return { code: 500, msg: '网络连接失败，请重试' }
  }
}
