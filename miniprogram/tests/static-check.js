#!/usr/bin/env node
/**
 * 静态自检（不依赖微信开发者工具、不依赖后端）：
 * 1. 所有 JS：node --check 语法校验
 * 2. 所有 JSON：可解析；app.json 页面/图标/project.config.json 关键项
 * 3. 每个页面具备 .js/.json/.wxml/.wxss；WXML 标签配平、mustache 配平、事件处理函数在页面 JS 中存在
 * 4. WXSS 大括号配平、禁止 @import 外链等
 *
 * 运行：node tests/static-check.js
 */
const fs = require('fs')
const path = require('path')
const { spawnSync } = require('child_process')

const ROOT = path.resolve(__dirname, '..')
const errors = []
const stats = { js: 0, json: 0, wxml: 0, wxss: 0, handlers: 0, pages: 0 }

function rel(file) {
  return path.relative(ROOT, file).replace(/\\/g, '/')
}

function walk(dir, exts) {
  const out = []
  if (!fs.existsSync(dir)) return out
  for (const name of fs.readdirSync(dir)) {
    if (name === 'node_modules' || name === '.git') continue
    const full = path.join(dir, name)
    const st = fs.statSync(full)
    if (st.isDirectory()) out.push(...walk(full, exts))
    else if (exts.indexOf(path.extname(name).toLowerCase()) >= 0) out.push(full)
  }
  return out
}

function fail(file, message) {
  errors.push(rel(file) + ': ' + message)
}

// ---------- 1. JS 语法 ----------
for (const file of walk(ROOT, ['.js'])) {
  stats.js++
  const r = spawnSync(process.execPath, ['--check', file], { encoding: 'utf8' })
  if (r.status !== 0) fail(file, 'JS 语法错误：' + (r.stderr || r.stdout || '').trim())
}

// ---------- 2. JSON ----------
const jsonCache = {}
for (const file of walk(ROOT, ['.json'])) {
  stats.json++
  try {
    jsonCache[file] = JSON.parse(fs.readFileSync(file, 'utf8'))
  } catch (e) {
    fail(file, 'JSON 解析失败：' + e.message)
  }
}

// ---------- 3. app.json / project.config.json ----------
function readJson(file) {
  if (jsonCache[file]) return jsonCache[file]
  try { return JSON.parse(fs.readFileSync(file, 'utf8')) } catch (e) { return null }
}

const appJson = readJson(path.join(ROOT, 'app.json')) || {}
const projectJson = readJson(path.join(ROOT, 'project.config.json')) || {}
const pages = appJson.pages || []

if (!pages.length) errors.push('app.json: 未声明 pages')
if (projectJson.appid !== 'touristappid') errors.push('project.config.json: appid 应为 touristappid')
if (!projectJson.setting || projectJson.setting.urlCheck !== false) errors.push('project.config.json: setting.urlCheck 应为 false')
if (!projectJson.setting || projectJson.setting.es6 !== true) errors.push('project.config.json: setting.es6 应为 true')

for (const page of pages) {
  stats.pages++
  const base = path.join(ROOT, page)
  for (const ext of ['.js', '.json', '.wxml', '.wxss']) {
    if (!fs.existsSync(base + ext)) errors.push('页面缺文件：' + page + ext)
  }
}

const tabBar = appJson.tabBar || {}
const tabList = tabBar.list || []
if (tabList.length < 3) errors.push('app.json: tabBar 至少应有 3 个 tab')
for (const tab of tabList) {
  if (pages.indexOf(tab.pagePath) < 0) errors.push('app.json: tabBar 页面不在 pages 中：' + tab.pagePath)
  for (const key of ['iconPath', 'selectedIconPath']) {
    if (tab[key] && !fs.existsSync(path.join(ROOT, tab[key]))) errors.push('app.json: tabBar 图标不存在：' + tab[key])
  }
}

// ---------- 4. WXML 标签 / mustache / 事件处理函数 ----------
function lineOf(src, index) {
  return src.slice(0, index).split('\n').length
}

function checkWxml(file) {
  stats.wxml++
  let src = fs.readFileSync(file, 'utf8')
  src = src.replace(/<!--[\s\S]*?-->/g, function (m) { return m.replace(/[^\n]/g, ' ') })
  const handlers = []
  const opens = []
  let i = 0

  while (i < src.length) {
    const ch = src[i]
    if (ch === '<') {
      // 标签结束位置需跳过属性引号里的 >（如 wx:if="{{count > 0}}"）
      let j = i + 1
      let quote = null
      while (j < src.length) {
        const c = src[j]
        if (quote) {
          if (c === quote) quote = null
        } else if (c === '"' || c === "'") {
          quote = c
        } else if (c === '>') {
          break
        }
        j++
      }
      if (j >= src.length) {
        fail(file, '第 ' + lineOf(src, i) + ' 行标签未闭合')
        break
      }
      const raw = src.slice(i + 1, j).trim()
      if (raw.startsWith('/')) {
        const name = raw.slice(1).trim()
        const top = opens.pop()
        if (!top) {
          fail(file, '第 ' + lineOf(src, i) + ' 行出现多余闭合标签 </' + name + '>')
        } else if (top.name !== name) {
          fail(file, '第 ' + lineOf(src, i) + ' 行闭合标签 </' + name + '> 与第 ' + top.line + ' 行 <' + top.name + '> 不匹配')
        }
      } else {
        const selfClose = /\/\s*$/.test(raw)
        const content = raw.replace(/\/\s*$/, '').trim()
        const name = content.split(/\s+/)[0]
        if (!/^[a-zA-Z][\w-]*$/.test(name)) {
          fail(file, '第 ' + lineOf(src, i) + ' 行无法识别的标签：<' + raw.slice(0, 30) + '>')
        } else {
          // 事件处理函数：bindtap="foo" / catchtap="foo" / bindinput="foo" / catchtouchmove="foo"
          const attrRe = /(?:^|\s)((?:bind|catch|capture-bind|capture-catch)[a-z]+)\s*=\s*"([^"]*)"/g
          let m
          while ((m = attrRe.exec(content))) {
            const handler = m[2].trim()
            if (/^[A-Za-z_$][\w$]*$/.test(handler)) handlers.push({ name: handler, line: lineOf(src, i) })
          }
          if (!selfClose) opens.push({ name: name, line: lineOf(src, i) })
        }
      }
      i = j + 1
    } else if (ch === '{' && src[i + 1] === '{') {
      const end = src.indexOf('}}', i + 2)
      if (end < 0) {
        fail(file, '第 ' + lineOf(src, i) + ' 行 {{ 未闭合')
        break
      }
      i = end + 2
    } else {
      i++
    }
  }
  if (opens.length) {
    fail(file, '以下标签未闭合：' + opens.slice(-5).map(function (t) { return '<' + t.name + '>@' + t.line }).join(', '))
  }

  // 纯文本里的 mustache 计数（去掉注释后）
  const raw = fs.readFileSync(file, 'utf8').replace(/<!--[\s\S]*?-->/g, '')
  const openM = (raw.match(/\{\{/g) || []).length
  const closeM = (raw.match(/\}\}/g) || []).length
  if (openM !== closeM) fail(file, 'mustache 数量不配平：{{ × ' + openM + '，}} × ' + closeM)

  // 事件处理函数必须在页面 JS 中定义
  const jsFile = file.replace(/\.wxml$/, '.js')
  let jsSrc = ''
  try { jsSrc = fs.readFileSync(jsFile, 'utf8') } catch (e) { jsSrc = '' }
  const seen = {}
  for (const h of handlers) {
    stats.handlers++
    if (seen[h.name]) continue
    seen[h.name] = true
    const defRe = new RegExp('(?:^|\\n)\\s{2}(?:async\\s+)?' + h.name.replace(/\$/g, '\\$') + '\\s*\\(')
    if (!defRe.test(jsSrc)) {
      fail(file, '第 ' + h.line + ' 行绑定的事件处理函数 ' + h.name + ' 未在 ' + path.basename(jsFile) + ' 中定义')
    }
  }
}

for (const file of walk(ROOT, ['.wxml'])) checkWxml(file)

// ---------- 5. WXSS 配平 ----------
for (const file of walk(ROOT, ['.wxss'])) {
  stats.wxss++
  let src = fs.readFileSync(file, 'utf8').replace(/\/\*[\s\S]*?\*\//g, '')
  let depth = 0
  let bad = false
  for (let i = 0; i < src.length; i++) {
    if (src[i] === '{') depth++
    else if (src[i] === '}') {
      depth--
      if (depth < 0) { bad = true; break }
    }
  }
  if (bad || depth !== 0) fail(file, 'WXSS 大括号不配平（depth=' + depth + '）')
  if (/@import\s+['"]https?:/.test(src)) fail(file, 'WXSS 不应引入外链样式')
}

// ---------- 6. 额外约束：学生端不出现教师功能/旧 iframe ----------
const forbidden = [
  { re: /<iframe\b/i, label: 'WXML 中出现 iframe（必须原生页面）', exts: ['.wxml'] },
  { re: /\/api\/(?:checkin|answer|practice|mood|grade|file|message|todo|homework)/, label: '出现旧 /api 业务前缀（应使用 /biz）', exts: ['.js'] }
]
for (const file of walk(ROOT, ['.wxml', '.js', '.wxss'])) {
  if (file.indexOf(path.join(ROOT, 'tests')) === 0) continue
  const src = fs.readFileSync(file, 'utf8')
  for (const rule of forbidden) {
    if (rule.exts.indexOf(path.extname(file)) < 0) continue
    if (rule.re.test(src)) fail(file, rule.label)
  }
}

// ---------- 输出 ----------
console.log('静态自检范围：' + stats.pages + ' 个页面；JS ' + stats.js + ' 个；JSON ' + stats.json +
  ' 个；WXML ' + stats.wxml + ' 个；WXSS ' + stats.wxss + ' 个；事件绑定 ' + stats.handlers + ' 处')
if (errors.length) {
  console.error('\n发现 ' + errors.length + ' 个问题：')
  for (const e of errors) console.error('  ✗ ' + e)
  process.exit(1)
}
console.log('✓ 静态自检全部通过（JS 语法 / JSON / 页面文件 / WXML 标签与事件 / WXSS 配平）')
