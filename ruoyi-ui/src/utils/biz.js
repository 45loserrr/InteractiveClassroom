import request from '@/utils/request'
import { saveAs } from 'file-saver'

/**
 * 移动互动课堂业务接口（/biz/**）。
 *
 * 业务接口沿用原项目的 Result 结构：{ code: 200, msg, data }。
 * RuoYi 的 request 拦截器会自动带 Authorization: Bearer <token>，并处理 401 重新登录。
 * 返回的就是整个 Result，页面里取 res.data。
 */
export function bizGet(url, params) {
  return request({ url: '/biz/' + url, method: 'get', params })
}
export function bizPost(url, data) {
  return request({ url: '/biz/' + url, method: 'post', data: data || {} })
}
export function bizPut(url, data) {
  return request({ url: '/biz/' + url, method: 'put', data: data || {} })
}
export function bizDel(url, params) {
  return request({ url: '/biz/' + url, method: 'delete', params })
}

/** 下载后端返回的文件（CSV/Excel/附件等） */
export function bizDownload(url, params, filename) {
  return request({ url: '/biz/' + url, method: 'get', params, responseType: 'blob' }).then((blob) => {
    saveAs(blob, filename || 'download')
    return blob
  })
}

/** 上传文件（multipart/form-data） */
export function bizUpload(url, formData) {
  return request({
    url: '/biz/' + url,
    method: 'post',
    data: formData,
    headers: { 'Content-Type': 'multipart/form-data' }
  })
}

export function showData(res) {
  if (res && res.code === 200) return res.data
  return null
}

export function message(res) {
  return (res && res.msg) || ''
}

/** 当前选中的课堂（原页面沿用 localStorage 的 classroomId/classroomName/classroomCode） */
export function getClassroomId() {
  const id = Number(localStorage.getItem('classroomId') || 1)
  return id || 1
}
export function setCurrentClassroom(row) {
  if (!row) return
  localStorage.setItem('classroomId', row.id != null ? row.id : row.classroomId)
  if (row.code) localStorage.setItem('classroomCode', row.code)
  if (row.name) localStorage.setItem('classroomName', row.name)
}

/** 学生端当前课堂显示名 */
export function currentClassroomName() {
  return localStorage.getItem('classroomName') || '软件工程'
}

/** 简单 HTML 转义（打印、摘要等用） */
export function esc(s) {
  return String(s == null ? '' : s)
    .replace(/&/g, '&amp;')
    .replace(/</g, '&lt;')
    .replace(/>/g, '&gt;')
    .replace(/"/g, '&quot;')
    .replace(/'/g, '&#39;')
}

/**
 * 用新窗口打印一段完整 HTML（带简单表头）。
 * 与旧系统 window.open + document.write 的做法一致，便于保留打印样式。
 */
export function printHtml(title, bodyHtml) {
  const win = window.open('', '_blank', 'width=1000,height=700')
  if (!win) return
  win.document.write(
    '<!DOCTYPE html><html><head><meta charset="utf-8"><title>' + esc(title) + '</title>' +
      '<style>' +
      'body{font-family:"Microsoft YaHei",Arial,sans-serif;margin:24px;color:#1f2937}' +
      'h1{font-size:20px;margin:0 0 6px}h2{font-size:16px;margin:14px 0 8px}' +
      '.meta{color:#6b7280;font-size:13px;margin-bottom:14px}' +
      'table{border-collapse:collapse;width:100%;font-size:13px;margin:8px 0 16px}' +
      'th,td{border:1px solid #cbd5e1;padding:6px 8px;text-align:left;vertical-align:top}' +
      'th{background:#f1f5f9;font-weight:600}tr:nth-child(even) td{background:#fafafa}' +
      '.kv{display:flex;flex-wrap:wrap;gap:8px 24px;margin:8px 0 14px;font-size:14px}' +
      '.kv div{min-width:150px}.tag{display:inline-block;padding:1px 7px;border-radius:9px;background:#e0f2fe;color:#0369a1;font-size:12px}' +
      '@media print{body{margin:10mm}}' +
      '</style></head><body>' + bodyHtml + '</body></html>'
  )
  win.document.close()
  win.focus()
  setTimeout(() => { try { win.print() } catch (e) {} }, 300)
}

export function printHeader(title, sub) {
  const u = JSON.parse(localStorage.getItem('userInfo') || '{}')
  const name = u.nickName || u.userName || localStorage.getItem('realName') || '当前用户'
  return '<h1>' + esc(title) + '</h1><div class="meta">' +
    esc(sub || '') + ' ｜ 打印人：' + esc(name) + ' ｜ 打印时间：' + new Date().toLocaleString('zh-CN') +
    '</div>'
}
