/**
 * 展示层格式化工具（时间、选项、文件类型、倒计时等）。
 * 注意：iOS 的 Date 解析对 "yyyy-MM-dd HH:mm:ss" 不友好，这里手动解析。
 */
const config = require('./config')

function pad2(n) {
  return n < 10 ? '0' + n : '' + n
}

function parseTime(value) {
  if (value === null || value === undefined || value === '') return null
  if (value instanceof Date) return isNaN(value.getTime()) ? null : value
  if (typeof value === 'number') {
    const d = new Date(value)
    return isNaN(d.getTime()) ? null : d
  }
  const text = String(value).trim()
  const m = text.match(/^(\d{4})[-/](\d{1,2})[-/](\d{1,2})(?:[ T](\d{1,2}):(\d{1,2})(?::(\d{1,2}))?)?/)
  if (m) {
    const d = new Date(Number(m[1]), Number(m[2]) - 1, Number(m[3]),
      Number(m[4] || 0), Number(m[5] || 0), Number(m[6] || 0))
    return isNaN(d.getTime()) ? null : d
  }
  const fallback = new Date(text)
  return isNaN(fallback.getTime()) ? null : fallback
}

/** "2026-12-18 23:59:00" → "12-18 23:59"；解析失败原样返回 */
function shortTime(value) {
  const text = value === null || value === undefined ? '' : String(value)
  const m = text.match(/^\d{4}[-/](\d{1,2})[-/](\d{1,2})[ T](\d{1,2}):(\d{1,2})/)
  if (m) return pad2(Number(m[1])) + '-' + pad2(Number(m[2])) + ' ' + pad2(Number(m[3])) + ':' + pad2(Number(m[4]))
  return text || '—'
}

function formatSize(bytes) {
  const n = Number(bytes) || 0
  if (n < 1024) return n + ' B'
  if (n < 1024 * 1024) return (n / 1024).toFixed(1) + ' KB'
  return (n / (1024 * 1024)).toFixed(1) + ' MB'
}

/**
 * 把后端 "A.80|B.443|C.8080|D.3306" 解析成 [{ value:'A', text:'80', raw:'A.80' }]。
 * 没有前缀的选项按顺序补 A/B/C/D；返回数组便于 WXML 逐项渲染。
 */
function parseOptions(raw) {
  let parts = []
  if (Array.isArray(raw)) {
    parts = raw.map(function (item) {
      if (item && typeof item === 'object') return String(item.text || item.label || item.value || '')
      return String(item)
    })
  } else {
    parts = String(raw === null || raw === undefined ? '' : raw).split('|')
  }
  const list = []
  parts.forEach(function (item) {
    const s = String(item).trim()
    if (!s) return
    const m = s.match(/^([A-Za-z])[\.、:：\)]\s*(.*)$/)
    const value = (m ? m[1] : String.fromCharCode(65 + list.length)).toUpperCase()
    list.push({ value: value, text: m ? m[2] : s, raw: s })
  })
  return list
}

/** 记录里展示“你的选择”：A.80 形式（找不到时退回字母） */
function optionLabel(raw, value) {
  const v = value === null || value === undefined ? '' : String(value).toUpperCase()
  if (!v) return '—'
  const list = parseOptions(raw)
  for (let i = 0; i < list.length; i++) {
    if (list[i].value === v) return v + '. ' + list[i].text
  }
  return v
}

function difficultyLabel(value) {
  if (value === 'easy') return '简单'
  if (value === 'hard') return '困难'
  if (value === 'normal') return '中等'
  return value || '普通'
}

function extOf(name) {
  const text = String(name || '')
  const idx = text.lastIndexOf('.')
  return idx >= 0 ? text.slice(idx + 1).toLowerCase() : ''
}

function typeLabel(mime, name) {
  if (mime && config.FILE_TYPE_LABELS[mime]) return config.FILE_TYPE_LABELS[mime]
  const ext = extOf(name)
  return ext ? ext.toUpperCase() + ' 文件' : '文件'
}

function fileIcon(mime, name) {
  const ext = extOf(name)
  const m = String(mime || '')
  if (ext === 'pdf' || m === 'application/pdf') return '📕'
  if (['doc', 'docx'].indexOf(ext) >= 0 || m.indexOf('word') >= 0) return '📄'
  if (['xls', 'xlsx', 'csv'].indexOf(ext) >= 0 || m.indexOf('excel') >= 0 || m.indexOf('spreadsheet') >= 0 || m === 'text/csv') return '📊'
  if (['ppt', 'pptx'].indexOf(ext) >= 0 || m.indexOf('powerpoint') >= 0 || m.indexOf('presentation') >= 0) return '📽️'
  if (['jpg', 'jpeg', 'png', 'gif', 'webp', 'bmp'].indexOf(ext) >= 0 || m.indexOf('image/') === 0) return '🖼️'
  if (['txt', 'md'].indexOf(ext) >= 0 || m === 'text/plain') return '📝'
  if (['zip', 'rar', '7z'].indexOf(ext) >= 0) return '🗜️'
  return '📎'
}

/** 倒计时文本：mm:ss / hh:mm:ss / x天 hh:mm:ss */
function formatDuration(ms) {
  let total = Math.floor(Math.max(0, ms) / 1000)
  const days = Math.floor(total / 86400)
  total %= 86400
  const hours = Math.floor(total / 3600)
  const minutes = Math.floor((total % 3600) / 60)
  const seconds = total % 60
  if (days > 0) return days + '天 ' + pad2(hours) + ':' + pad2(minutes) + ':' + pad2(seconds)
  if (hours > 0) return pad2(hours) + ':' + pad2(minutes) + ':' + pad2(seconds)
  return pad2(minutes) + ':' + pad2(seconds)
}

function isOverdue(deadline, nowMs) {
  const d = parseTime(deadline)
  if (!d) return false
  return d.getTime() < (nowMs || Date.now())
}

function greetingText(date) {
  const d = date || new Date()
  const h = d.getHours()
  if (h < 6) return '夜深了'
  if (h < 9) return '早上好'
  if (h < 12) return '上午好'
  if (h < 14) return '中午好'
  if (h < 18) return '下午好'
  return '晚上好'
}

function todayText(date) {
  const d = date || new Date()
  const weeks = ['周日', '周一', '周二', '周三', '周四', '周五', '周六']
  return (d.getMonth() + 1) + '月' + d.getDate() + '日 ' + weeks[d.getDay()]
}

/** Promise 结果包装：永不 reject，供并行请求逐项兜底 */
function settle(promise) {
  return Promise.resolve(promise).then(
    function (data) { return { ok: true, data: data } },
    function (error) { return { ok: false, error: error } }
  )
}

module.exports = {
  pad2,
  parseTime,
  shortTime,
  formatSize,
  parseOptions,
  optionLabel,
  difficultyLabel,
  extOf,
  typeLabel,
  fileIcon,
  formatDuration,
  isOverdue,
  greetingText,
  todayText,
  settle
}
