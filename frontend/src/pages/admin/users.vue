<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { del, get, post, put } from '@/api/http'

const filters = reactive({
  keyword: '',
  role: '',
  status: ''
})
const sortValue = ref('id:asc')
const sortOptions = [
  { value: 'id:asc', label: '默认排序（ID 升序）' },
  { value: 'recentLogin:desc', label: '最近登录（新 → 旧）' },
  { value: 'createTime:desc', label: '创建时间（新 → 旧）' },
  { value: 'createTime:asc', label: '创建时间（旧 → 新）' },
  { value: 'username:asc', label: '账号（A → Z）' },
  { value: 'username:desc', label: '账号（Z → A）' },
  { value: 'status:asc', label: '状态（禁用在前）' },
  { value: 'id:desc', label: 'ID（大到小）' }
]
const users = ref([])
const usersLoaded = ref(false)
const logs = ref([])
const logsLoaded = ref(false)
const online = ref([])
const onlineLoaded = ref(false)
const statsReady = ref(false)
const stats = reactive({
  userCount: 0,
  teacherCount: 0,
  studentCount: 0,
  onlineCount: 0,
  todayLogin: 0,
  todayFail: 0,
  activeAccounts: 0,
  loginFailRate: 0,
  trend: []
})
const editVisible = ref(false)
const editForm = reactive({
  id: '',
  username: '',
  password: '',
  realName: '',
  role: 'student',
  status: '1',
  phone: '',
  accountExpireTime: '',
  loginWhitelist: ''
})
const logFilters = reactive({
  keyword: '',
  success: '',
  dateFrom: '',
  dateTo: ''
})
const importVisible = ref(false)
const importText = ref('')
const importFileName = ref('')
const importResult = ref(null)
const importing = ref(false)
const detailVisible = ref(false)
const detail = ref(null)
const printTime = ref('')

const editTitle = computed(() => (editForm.id ? '编辑用户 #' + editForm.id : '新增用户'))

const statCards = computed(() => {
  if (!statsReady.value) {
    return []
  }
  const d = stats
  return [
    { label: '用户总数', value: d.userCount },
    { label: '老师（管理员）', value: d.teacherCount },
    { label: '学生', value: d.studentCount },
    { label: '当前在线', value: d.onlineCount },
    { label: '今日登录成功', value: d.todayLogin },
    { label: '今日登录失败', value: d.todayFail },
    { label: '登录失败率', value: d.loginFailRate + '%', tip: '累计失败次数 ÷ 累计登录尝试次数' },
    { label: '活跃账号', value: d.activeAccounts, tip: '有成功登录记录的去重账号数' }
  ]
})

const trendMax = computed(() => {
  let max = 1
  for (const item of stats.trend) {
    const value = Math.max(Number(item.success) || 0, Number(item.fail) || 0)
    if (value > max) max = value
  }
  return max
})

function parseCsvRecords(text, delimiter) {
  const rows = []
  let row = []
  let field = ''
  let quoted = false
  for (let i = 0; i < text.length; i++) {
    const c = text[i]
    if (quoted) {
      if (c === '"') {
        if (text[i + 1] === '"') {
          field += '"'
          i++
        } else {
          quoted = false
        }
      } else {
        field += c
      }
    } else if (c === '"') {
      quoted = true
    } else if (c === delimiter) {
      row.push(field)
      field = ''
    } else if (c === '\r' || c === '\n') {
      if (c === '\r' && text[i + 1] === '\n') i++
      row.push(field)
      field = ''
      rows.push(row)
      row = []
    } else {
      field += c
    }
  }
  if (field.length > 0 || row.length > 0) {
    row.push(field)
    rows.push(row)
  }
  return rows.filter((cells) => cells.some((cell) => cell.trim() !== ''))
}

const importPreview = computed(() => {
  const text = importText.value.replace(/^\uFEFF/, '')
  if (!text.trim()) {
    return { headers: [], rows: [], total: 0 }
  }
  const delimiter = text.includes('\t') && !text.includes(',') ? '\t' : ','
  const records = parseCsvRecords(text, delimiter)
  if (!records.length) {
    return { headers: [], rows: [], total: 0 }
  }
  return {
    headers: records[0].map((cell) => cell.trim()),
    rows: records.slice(1, 6),
    total: Math.max(0, records.length - 1)
  }
})

function barPx(value) {
  const number = Number(value) || 0
  if (!number) return '0px'
  return Math.max(4, Math.round(number / trendMax.value * 56)) + 'px'
}

function toDateTimeInput(value) {
  if (!value) return ''
  return String(value).replace(' ', 'T').slice(0, 16)
}

function fromDateTimeInput(value) {
  if (!value) return null
  const text = String(value).replace('T', ' ')
  return text.length === 16 ? text + ':00' : text.slice(0, 19)
}

async function loadStats() {
  try {
    const res = await get('/api/admin/stats')
    if (res.code !== 200) return
    const d = res.data || {}
    stats.userCount = d.userCount || 0
    stats.teacherCount = d.teacherCount || 0
    stats.studentCount = d.studentCount || 0
    stats.onlineCount = d.onlineCount || 0
    stats.todayLogin = d.todayLogin || 0
    stats.todayFail = d.todayFail || 0
    stats.activeAccounts = d.activeAccounts || 0
    stats.loginFailRate = d.loginFailRate || 0
    stats.trend = Array.isArray(d.trend) ? d.trend : []
    statsReady.value = true
  } catch (error) {
    return
  }
}

async function loadUsers() {
  try {
    const keyword = filters.keyword.trim()
    const role = filters.role
    const status = filters.status
    const parts = sortValue.value.split(':')
    let url = '/api/admin/users?keyword=' + encodeURIComponent(keyword)
    if (role) url += '&role=' + encodeURIComponent(role)
    if (status !== '') url += '&status=' + encodeURIComponent(status)
    url += '&sort=' + encodeURIComponent(parts[0]) + '&order=' + encodeURIComponent(parts[1] || 'asc')
    const res = await get(url)
    if (res.code !== 200) return
    users.value = res.data || []
    usersLoaded.value = true
  } catch (error) {
    return
  }
}

function resetUserFilters() {
  filters.keyword = ''
  filters.role = ''
  filters.status = ''
  sortValue.value = 'id:asc'
  loadUsers()
}

function findUser(id) {
  return users.value.find((item) => item.id === id) || null
}

function openAdd() {
  editForm.id = ''
  editForm.username = ''
  editForm.password = ''
  editForm.realName = ''
  editForm.role = 'student'
  editForm.status = '1'
  editForm.phone = ''
  editForm.accountExpireTime = ''
  editForm.loginWhitelist = ''
  editVisible.value = true
}

function openEdit(id) {
  const u = findUser(id)
  if (!u) return
  editForm.id = String(u.id)
  editForm.username = u.username
  editForm.password = ''
  editForm.realName = u.realName || ''
  editForm.role = u.role
  editForm.status = String(u.status)
  editForm.phone = u.phone || ''
  editForm.accountExpireTime = toDateTimeInput(u.accountExpireTime)
  editForm.loginWhitelist = u.loginWhitelist || ''
  editVisible.value = true
}

function closeEdit() {
  editVisible.value = false
}

async function saveUser() {
  const id = editForm.id
  const body = {
    realName: editForm.realName.trim(),
    role: editForm.role,
    status: Number(editForm.status),
    phone: editForm.phone.trim(),
    accountExpireTime: fromDateTimeInput(editForm.accountExpireTime),
    loginWhitelist: editForm.loginWhitelist.trim()
  }
  if (!id) {
    body.username = editForm.username.trim()
    body.password = editForm.password
    if (!body.username || !body.password) {
      ElMessage.warning('账号和初始密码都要填')
      return
    }
  }
  try {
    const res = id
      ? await put('/api/admin/users/' + id, body)
      : await post('/api/admin/users', body)
    if (res.code !== 200) return
    closeEdit()
    ElMessage.success(id ? '用户信息已保存' : '用户已添加')
    await loadUsers()
    await loadStats()
  } catch (error) {
    return
  }
}

async function resetPassword(id) {
  const pwd = window.prompt('输入新密码（6-20 位）')
  if (!pwd) return
  try {
    const res = await put('/api/admin/users/' + id + '/password', { password: pwd })
    if (res.code === 200) {
      ElMessage.success('密码已重置')
      await loadUsers()
    }
  } catch (error) {
    return
  }
}

async function toggleStatus(id, status) {
  const u = findUser(id)
  if (!u) return
  if (status === 1 && !window.confirm('确定禁用 ' + u.username + ' 吗？')) return
  try {
    const res = await put('/api/admin/users/' + id, { status: status === 1 ? 0 : 1 })
    if (res.code === 200) {
      ElMessage.success(status === 1 ? '已禁用该账号' : '已启用该账号')
      await loadUsers()
      await loadStats()
    }
  } catch (error) {
    return
  }
}

async function removeUser(id) {
  const u = findUser(id)
  if (!u) return
  if (!window.confirm('确定删除 ' + u.username + ' 吗？')) return
  try {
    const res = await del('/api/admin/users/' + id)
    if (res.code === 200) {
      ElMessage.success('已删除')
      await loadUsers()
      await loadStats()
    }
  } catch (error) {
    return
  }
}

function openImport() {
  importResult.value = null
  importVisible.value = true
}

function closeImport() {
  importVisible.value = false
}

function clearImport() {
  importText.value = ''
  importFileName.value = ''
  importResult.value = null
}

function fillImportTemplate() {
  importText.value = 'username,password,realName,role,phone\nstu07,123456,小明,student,13800000000\n'
  importFileName.value = ''
  importResult.value = null
}

async function onImportFile(event) {
  const input = event.target
  const file = input.files && input.files[0]
  if (!file) return
  if (!/\.csv$/i.test(file.name)) {
    ElMessage.warning('请选择 .csv 文件')
    input.value = ''
    return
  }
  if (file.size > 1024 * 1024) {
    ElMessage.warning('CSV 文件不能超过 1MB')
    input.value = ''
    return
  }
  try {
    const text = await file.text()
    importText.value = text.replace(/^\uFEFF/, '')
    importFileName.value = file.name
    importResult.value = null
  } catch (error) {
    ElMessage.error('读取文件失败，请重试')
  }
  input.value = ''
}

async function submitImport() {
  if (importing.value) return
  if (!importText.value.trim()) {
    ElMessage.warning('请先粘贴 CSV 内容或选择 CSV 文件')
    return
  }
  importing.value = true
  try {
    const res = await post('/api/admin/users/import', { csvText: importText.value })
    if (res.code !== 200) return
    importResult.value = res.data || null
    ElMessage.success(res.msg || '导入完成')
    const result = res.data || {}
    if ((result.success || 0) > 0) {
      await loadUsers()
      await loadStats()
    }
  } catch (error) {
    return
  } finally {
    importing.value = false
  }
}

async function openDetail(id) {
  detail.value = null
  detailVisible.value = true
  try {
    const res = await get('/api/admin/users/' + id)
    if (res.code !== 200) {
      detailVisible.value = false
      return
    }
    detail.value = res.data || null
  } catch (error) {
    detailVisible.value = false
  }
}

function closeDetail() {
  detailVisible.value = false
}

async function loadLogs() {
  if (logFilters.dateFrom && logFilters.dateTo && logFilters.dateFrom > logFilters.dateTo) {
    ElMessage.warning('开始日期不能晚于结束日期')
    return
  }
  try {
    const params = []
    const keyword = logFilters.keyword.trim()
    if (keyword) params.push('keyword=' + encodeURIComponent(keyword))
    if (logFilters.success !== '') params.push('success=' + encodeURIComponent(logFilters.success))
    if (logFilters.dateFrom) params.push('dateFrom=' + encodeURIComponent(logFilters.dateFrom))
    if (logFilters.dateTo) params.push('dateTo=' + encodeURIComponent(logFilters.dateTo))
    const res = await get('/api/admin/logs' + (params.length ? '?' + params.join('&') : ''))
    if (res.code !== 200) return
    logs.value = res.data || []
    logsLoaded.value = true
  } catch (error) {
    return
  }
}

function resetLogFilters() {
  logFilters.keyword = ''
  logFilters.success = ''
  logFilters.dateFrom = ''
  logFilters.dateTo = ''
  loadLogs()
}

async function loadOnline() {
  try {
    const res = await get('/api/admin/online')
    if (res.code !== 200) return
    online.value = res.data || []
    onlineLoaded.value = true
  } catch (error) {
    return
  }
}

function csvCell(value) {
  const text = value === null || value === undefined ? '' : String(value)
  if (/[",\r\n]/.test(text)) {
    return '"' + text.replace(/"/g, '""') + '"'
  }
  return text
}

function exportUsers() {
  const header = ['账号', '姓名', '角色', '状态', '手机号', '最近登录时间', '最近登录IP', '账号有效期', '登录白名单', '创建时间']
  const lines = [header.map(csvCell).join(',')]
  for (let i = 0; i < users.value.length; i++) {
    const u = users.value[i]
    lines.push([
      u.username,
      u.realName,
      u.role === 'teacher' ? '老师（管理员）' : '学生',
      u.status === 1 ? '正常' : '禁用',
      u.phone || '',
      u.lastLoginTime || '',
      u.lastLoginIp || '',
      u.accountExpireTime || '永久有效',
      u.loginWhitelist || '',
      u.createTime || ''
    ].map(csvCell).join(','))
  }
  const blob = new Blob(['\uFEFF' + lines.join('\r\n')], { type: 'text/csv;charset=utf-8' })
  const url = URL.createObjectURL(blob)
  const a = document.createElement('a')
  a.href = url
  a.download = '用户列表.csv'
  document.body.appendChild(a)
  a.click()
  a.remove()
  window.setTimeout(() => URL.revokeObjectURL(url), 1000)
}

function printPage() {
  printTime.value = new Date().toLocaleString('zh-CN', { hour12: false })
  window.print()
}

onMounted(() => {
  loadStats()
  loadUsers()
  loadLogs()
  loadOnline()
})
</script>

<template>
  <div class="container">
    <h1 class="page-title">用户管理</h1>
    <p class="page-desc">老师即管理员，系统只保留老师与学生两种角色。账号开通、有效期、登录白名单与登录审计都在这里管理。</p>

    <div class="grid" id="statCards">
      <div v-for="card in statCards" :key="card.label" class="card" style="margin-bottom:0;" :title="card.tip || ''">
        <h2 style="margin-bottom:4px;">{{ card.value }}</h2>
        <p class="muted" style="margin:0;">{{ card.label }}</p>
      </div>
    </div>

    <div class="card" v-if="statsReady && stats.trend.length">
      <h2>近 7 天登录趋势</h2>
      <div class="trend-row">
        <div class="trend-col" v-for="item in stats.trend" :key="item.date">
          <div class="trend-bars">
            <div class="trend-bar ok" :style="{ height: barPx(item.success) }" :title="'成功 ' + item.success"></div>
            <div class="trend-bar fail" :style="{ height: barPx(item.fail) }" :title="'失败 ' + item.fail"></div>
          </div>
          <div class="trend-date">{{ String(item.date).slice(5) }}</div>
          <div class="trend-nums">{{ item.success }}/{{ item.fail }}</div>
        </div>
      </div>
      <p class="muted" style="margin:6px 0 0;">蓝色为成功登录，红色为失败登录；数字为 成功/失败 次数。</p>
    </div>

    <div class="card">
      <h2>账号列表</h2>
      <div class="filters">
        <div class="field wide">
          <label for="keyword">关键词（账号/姓名/手机号）</label>
          <input class="input" id="keyword" type="text" placeholder="例如：stu" v-model="filters.keyword" @keyup.enter="loadUsers">
        </div>
        <div class="field">
          <label for="roleFilter">角色</label>
          <select class="input" id="roleFilter" v-model="filters.role">
            <option value="">全部</option>
            <option value="teacher">老师（管理员）</option>
            <option value="student">学生</option>
          </select>
        </div>
        <div class="field">
          <label for="statusFilter">状态</label>
          <select class="input" id="statusFilter" v-model="filters.status">
            <option value="">全部</option>
            <option value="1">正常</option>
            <option value="0">禁用</option>
          </select>
        </div>
        <div class="field">
          <label for="sortFilter">排序</label>
          <select class="input" id="sortFilter" v-model="sortValue" @change="loadUsers">
            <option v-for="item in sortOptions" :key="item.value" :value="item.value">{{ item.label }}</option>
          </select>
        </div>
        <button class="btn btn-primary" @click="loadUsers">查询</button>
        <button class="btn" @click="resetUserFilters">重置</button>
      </div>
      <div class="filters" style="margin-top:10px;">
        <button class="btn" @click="openAdd">新增用户</button>
        <button class="btn" @click="openImport">导入用户</button>
        <button class="btn" @click="exportUsers">导出 CSV</button>
        <button class="btn" @click="printPage">打印</button>
      </div>

      <div class="table-wrap">
        <table class="table">
          <thead>
          <tr>
            <th>ID</th><th>账号</th><th>姓名</th><th>角色</th><th>手机号</th><th>状态</th><th>最近登录</th><th>登录 IP</th><th>账号有效期</th><th>操作</th>
          </tr>
          </thead>
          <tbody id="userBody">
            <tr v-for="u in users" :key="u.id">
              <td>{{ u.id }}</td>
              <td>{{ u.username }}</td>
              <td>{{ u.realName }}</td>
              <td>{{ u.role === 'teacher' ? '老师（管理员）' : '学生' }}</td>
              <td>{{ u.phone || '—' }}</td>
              <td><span v-if="u.status === 1" class="tag">正常</span><span v-else class="tag" style="color:#a33;background:#fff0f0;">禁用</span></td>
              <td class="nowrap">{{ u.lastLoginTime || '从未登录' }}</td>
              <td class="nowrap">{{ u.lastLoginIp || '—' }}</td>
              <td class="nowrap">
                <template v-if="u.accountExpireTime">
                  <span>{{ u.accountExpireTime }}</span>
                  <span v-if="u.expired" class="tag" style="color:#a33;background:#fff0f0;margin-left:4px;">已过期</span>
                </template>
                <template v-else>永久有效</template>
              </td>
              <td>
                <div class="actions">
                  <button class="btn btn-sm" @click="openDetail(u.id)">详情</button>
                  <button class="btn btn-sm" @click="openEdit(u.id)">编辑</button>
                  <button class="btn btn-sm" @click="resetPassword(u.id)">重置密码</button>
                  <button class="btn btn-sm" @click="toggleStatus(u.id, u.status)">{{ u.status === 1 ? '禁用' : '启用' }}</button>
                  <button class="btn btn-sm btn-danger" @click="removeUser(u.id)">删除</button>
                </div>
              </td>
            </tr>
            <tr v-if="usersLoaded && !users.length"><td colspan="10" class="muted">没有匹配的用户</td></tr>
          </tbody>
        </table>
      </div>
      <p class="notice" id="userTip" hidden></p>
    </div>

    <div class="card" id="editCard" :style="{ display: editVisible ? 'block' : 'none' }">
      <h2 id="editTitle">{{ editTitle }}</h2>
      <input type="hidden" id="editId" v-model="editForm.id">
      <div class="form-grid">
        <div class="form-row">
          <label>账号</label>
          <input class="input" id="editUsername" type="text" maxlength="50" v-model="editForm.username" :disabled="!!editForm.id">
          <p class="field-hint" v-if="editForm.id">账号创建后不可修改</p>
        </div>
        <div class="form-row" v-if="!editForm.id">
          <label id="pwdLabel">初始密码</label>
          <input class="input" id="editPassword" type="password" maxlength="20" placeholder="6-20 位" v-model="editForm.password">
        </div>
        <div class="form-row">
          <label>真实姓名</label>
          <input class="input" id="editRealName" type="text" maxlength="50" v-model="editForm.realName">
        </div>
        <div class="form-row">
          <label>角色</label>
          <select class="input" id="editRole" v-model="editForm.role">
            <option value="student">学生</option>
            <option value="teacher">老师（管理员）</option>
          </select>
        </div>
        <div class="form-row">
          <label>状态</label>
          <select class="input" id="editStatus" v-model="editForm.status">
            <option value="1">正常</option>
            <option value="0">禁用</option>
          </select>
        </div>
        <div class="form-row">
          <label>手机号</label>
          <input class="input" id="editPhone" type="text" maxlength="30" placeholder="选填" v-model="editForm.phone">
        </div>
        <div class="form-row">
          <label for="editExpire">账号有效期（留空为永久）</label>
          <div style="display:flex;gap:6px;">
            <input class="input" id="editExpire" type="datetime-local" v-model="editForm.accountExpireTime">
            <button class="btn btn-sm" type="button" @click="editForm.accountExpireTime = ''">永久</button>
          </div>
          <p class="field-hint">到期后该账号无法登录，已登录会话不受影响。</p>
        </div>
        <div class="form-row">
          <label>登录白名单（留空不限制）</label>
          <input class="input" id="editWhitelist" type="text" maxlength="255" placeholder="例如：127.0.0.1,192.168.*" v-model="editForm.loginWhitelist">
          <p class="field-hint">多个地址用英文逗号分隔，支持 IP、前缀通配（192.168.*）和 localhost。</p>
        </div>
      </div>
      <div style="margin-top:14px;display:flex;gap:10px;align-items:center;flex-wrap:wrap;">
        <button class="btn btn-primary" @click="saveUser">保存</button>
        <button class="btn" @click="closeEdit">取消</button>
        <span class="muted" v-if="editForm.id">修改密码请使用列表中的“重置密码”。</span>
      </div>
      <p class="notice" id="editTip" hidden></p>
    </div>

    <div class="card">
      <h2>登录日志 <span class="muted" style="font-weight:normal;font-size:13px;">最多显示最近 500 条</span></h2>
      <div class="filters">
        <div class="field wide">
          <label for="logKeyword">关键词（账号/IP/设备/地点）</label>
          <input class="input" id="logKeyword" type="text" placeholder="例如：teacher" v-model="logFilters.keyword" @keyup.enter="loadLogs">
        </div>
        <div class="field">
          <label for="logSuccess">结果</label>
          <select class="input" id="logSuccess" v-model="logFilters.success">
            <option value="">全部</option>
            <option value="1">成功</option>
            <option value="0">失败</option>
          </select>
        </div>
        <div class="field">
          <label for="logFrom">开始日期</label>
          <input class="input" id="logFrom" type="date" v-model="logFilters.dateFrom">
        </div>
        <div class="field">
          <label for="logTo">结束日期</label>
          <input class="input" id="logTo" type="date" v-model="logFilters.dateTo">
        </div>
        <button class="btn btn-primary" @click="loadLogs">查询</button>
        <button class="btn" @click="resetLogFilters">重置</button>
      </div>
      <div class="table-wrap">
        <table class="table">
          <thead>
          <tr><th>时间</th><th>账号</th><th>结果</th><th>登录 IP</th><th>设备</th><th>地点</th></tr>
          </thead>
          <tbody id="logBody">
            <tr v-for="(r, index) in logs" :key="r.id || index">
              <td class="nowrap">{{ r.loginTime }}</td>
              <td>{{ r.username }}</td>
              <td><span v-if="r.success === 1" class="tag">成功</span><span v-else class="tag" style="color:#a33;background:#fff0f0;">失败</span></td>
              <td>{{ r.ip || '' }}</td>
              <td>{{ r.device || '—' }}</td>
              <td>{{ r.location || '—' }}</td>
            </tr>
            <tr v-if="logsLoaded && !logs.length"><td colspan="6" class="muted">暂无日志</td></tr>
          </tbody>
        </table>
      </div>
    </div>

    <div class="card">
      <h2>当前在线</h2>
      <table class="table">
        <thead>
        <tr><th>账号</th><th>姓名</th><th>角色</th></tr>
        </thead>
        <tbody id="onlineBody">
          <tr v-for="(r, index) in online" :key="index">
            <td>{{ r.username }}</td>
            <td>{{ r.realName }}</td>
            <td>{{ r.role === 'teacher' ? '老师（管理员）' : '学生' }}</td>
          </tr>
          <tr v-if="onlineLoaded && !online.length"><td colspan="3" class="muted">无人在线</td></tr>
        </tbody>
      </table>
    </div>
  </div>

  <div class="overlay" :class="{ show: importVisible }">
    <div class="modal" role="dialog" aria-modal="true" aria-label="批量导入用户">
      <h3>批量导入用户</h3>
      <p class="muted" style="margin-top:0;">CSV 表头：username,password,realName,role,phone。密码 6-20 位，role 仅支持 teacher 或 student；重复账号会跳过，错误行会带行号与字段名回显。</p>
      <div class="filters" style="margin-bottom:10px;">
        <button class="btn btn-sm" type="button" @click="fillImportTemplate">填入示例</button>
        <label class="btn btn-sm" style="cursor:pointer;display:inline-block;">
          选择 CSV 文件
          <input type="file" accept=".csv,text/csv" style="display:none" @change="onImportFile">
        </label>
        <button class="btn btn-sm" type="button" @click="clearImport">清空</button>
        <span v-if="importFileName" class="muted">已读取：{{ importFileName }}</span>
      </div>
      <textarea class="input import-text" v-model="importText" rows="8" placeholder="username,password,realName,role,phone&#10;stu07,123456,小明,student,13800000000" spellcheck="false"></textarea>
      <p class="muted" style="margin:6px 0 0;">预计数据行：{{ importPreview.total }} 行（以表头后的非空记录计）</p>
      <div v-if="importPreview.headers.length" style="margin-top:8px;">
        <p class="muted" style="margin:0 0 4px;">数据预览（前 5 行，共 {{ importPreview.total }} 行数据）</p>
        <div class="preview-wrap">
          <table class="table">
            <thead>
            <tr><th v-for="(h, i) in importPreview.headers" :key="i">{{ h }}</th></tr>
            </thead>
            <tbody>
              <tr v-for="(row, ri) in importPreview.rows" :key="ri">
                <td v-for="(cell, ci) in row" :key="ci">{{ cell }}</td>
              </tr>
            </tbody>
          </table>
        </div>
      </div>

      <div v-if="importResult" style="margin-top:12px;">
        <div class="import-stats">
          <div class="import-stat"><b>{{ importResult.total }}</b><span>总行数</span></div>
          <div class="import-stat"><b style="color:#256d36;">{{ importResult.success }}</b><span>成功</span></div>
          <div class="import-stat"><b style="color:#a66300;">{{ importResult.skipped }}</b><span>重复跳过</span></div>
          <div class="import-stat"><b style="color:#a33;">{{ importResult.failed }}</b><span>失败</span></div>
        </div>
        <table v-if="importResult.failures && importResult.failures.length" class="table">
          <thead>
          <tr><th>行号</th><th>账号</th><th>字段</th><th>原因</th></tr>
          </thead>
          <tbody>
            <tr v-for="(f, index) in importResult.failures" :key="index">
              <td>{{ f.row }}</td>
              <td>{{ f.username || '—' }}</td>
              <td>{{ f.field || '—' }}</td>
              <td>{{ f.message }}</td>
            </tr>
          </tbody>
        </table>
        <p v-if="!importResult.failed" class="muted" style="margin-bottom:0;">没有失败行。</p>
      </div>

      <div class="modal-actions">
        <button class="btn" type="button" @click="closeImport">关闭</button>
        <button class="btn btn-primary" type="button" :disabled="importing" @click="submitImport">{{ importing ? '导入中…' : '开始导入' }}</button>
      </div>
    </div>
  </div>

  <div class="overlay" :class="{ show: detailVisible }">
    <div class="modal" role="dialog" aria-modal="true" aria-label="用户详情">
      <h3>用户详情</h3>
      <template v-if="detail">
        <p class="muted" style="margin-top:0;">
          {{ detail.username }} · {{ detail.realName || '未填姓名' }}
          <span v-if="detail.online" class="tag" style="margin-left:6px;">当前在线</span>
          <span v-if="detail.expired" class="tag" style="margin-left:6px;color:#a33;background:#fff0f0;">账号已过期</span>
        </p>
        <dl class="detail-grid">
          <div><dt>用户 ID</dt><dd>{{ detail.id }}</dd></div>
          <div><dt>角色</dt><dd>{{ detail.role === 'teacher' ? '老师（管理员）' : '学生' }}</dd></div>
          <div><dt>状态</dt><dd>{{ detail.status === 1 ? '正常' : '禁用' }}</dd></div>
          <div><dt>手机号</dt><dd>{{ detail.phone || '—' }}</dd></div>
          <div><dt>账号有效期</dt><dd>{{ detail.accountExpireTime || '永久有效' }}</dd></div>
          <div><dt>登录白名单</dt><dd>{{ detail.loginWhitelist || '未限制' }}</dd></div>
          <div><dt>最近登录时间</dt><dd>{{ detail.lastLoginTime || '从未登录' }}</dd></div>
          <div><dt>最近登录 IP</dt><dd>{{ detail.lastLoginIp || '—' }}</dd></div>
          <div><dt>创建时间</dt><dd>{{ detail.createTime || '—' }}</dd></div>
          <div><dt>密码修改时间</dt><dd>{{ detail.pwdUpdateTime || '—' }}</dd></div>
          <div><dt>成功登录次数</dt><dd>{{ detail.loginCount }}</dd></div>
          <div><dt>失败登录次数</dt><dd>{{ detail.failCount }}</dd></div>
        </dl>
        <div style="margin:4px 0 8px;">
          <span class="muted">可见菜单（{{ (detail.menus || []).length }} 个）：</span>
          <span v-for="m in detail.menus || []" :key="m.id" class="tag menu-tag" :class="{ off: m.visible !== 1 }">{{ m.name }}<template v-if="m.visible !== 1">（隐藏）</template></span>
          <span v-if="!(detail.menus || []).length" class="muted">暂无菜单</span>
        </div>
        <h4 style="font-size:14px;margin:12px 0 6px;">最近登录记录（最多 20 条）</h4>
        <table class="table">
          <thead>
          <tr><th>时间</th><th>结果</th><th>登录 IP</th><th>设备</th><th>地点</th></tr>
          </thead>
          <tbody>
            <tr v-for="(r, index) in detail.recentLogs || []" :key="r.id || index">
              <td class="nowrap">{{ r.loginTime }}</td>
              <td><span v-if="r.success === 1" class="tag">成功</span><span v-else class="tag" style="color:#a33;background:#fff0f0;">失败</span></td>
              <td>{{ r.ip || '—' }}</td>
              <td>{{ r.device || '—' }}</td>
              <td>{{ r.location || '—' }}</td>
            </tr>
            <tr v-if="!detail.recentLogs || !detail.recentLogs.length"><td colspan="5" class="muted">暂无登录记录</td></tr>
          </tbody>
        </table>
      </template>
      <p v-else class="muted">加载中…</p>
      <div class="modal-actions">
        <button class="btn" type="button" @click="closeDetail">关闭</button>
      </div>
    </div>
  </div>

  <div id="printArea">
    <h2>账号台账</h2>
    <p>共 {{ users.length }} 个账号　打印时间：{{ printTime }}</p>
    <table>
      <thead>
      <tr><th>ID</th><th>账号</th><th>姓名</th><th>角色</th><th>手机号</th><th>状态</th><th>最近登录</th><th>最近登录 IP</th><th>账号有效期</th></tr>
      </thead>
      <tbody>
        <tr v-for="u in users" :key="u.id">
          <td>{{ u.id }}</td>
          <td>{{ u.username }}</td>
          <td>{{ u.realName }}</td>
          <td>{{ u.role === 'teacher' ? '老师（管理员）' : '学生' }}</td>
          <td>{{ u.phone || '' }}</td>
          <td>{{ u.status === 1 ? '正常' : '禁用' }}</td>
          <td>{{ u.lastLoginTime || '从未登录' }}</td>
          <td>{{ u.lastLoginIp || '' }}</td>
          <td>{{ u.accountExpireTime || '永久有效' }}</td>
        </tr>
      </tbody>
    </table>
  </div>
</template>

<style scoped>
.filters { display: flex; flex-wrap: wrap; gap: 10px; align-items: flex-end; }
.filters .field { min-width: 140px; }
.filters .field.wide { min-width: 210px; flex: 1 1 210px; max-width: 300px; }
.filters .field label { display: block; margin-bottom: 5px; color: #444; font-size: 13px; }
.btn-sm { padding: 4px 9px; font-size: 12px; }
.btn-danger { background: #fff0f0; border-color: #e5b4b4; color: #a33; }
.actions { display: flex; flex-wrap: wrap; gap: 5px; white-space: nowrap; }
.table-wrap { overflow-x: auto; margin-top: 12px; }
.table-wrap .table { min-width: 1000px; }
.nowrap { white-space: nowrap; }
.trend-row { display: flex; align-items: flex-end; gap: 10px; flex-wrap: wrap; }
.trend-col { flex: 1 1 70px; max-width: 120px; text-align: center; }
.trend-bars { height: 64px; display: flex; align-items: flex-end; justify-content: center; gap: 4px; border-bottom: 1px solid #dbe8fb; }
.trend-bar { width: 16px; border-radius: 2px 2px 0 0; }
.trend-bar.ok { background: #1a73e8; }
.trend-bar.fail { background: #e58b8b; }
.trend-date { font-size: 12px; color: #666; margin-top: 4px; }
.trend-nums { font-size: 12px; color: #333; }
.form-grid { display: grid; grid-template-columns: repeat(auto-fill, minmax(230px, 1fr)); gap: 12px 16px; }
.form-grid .form-row { margin-bottom: 0; }
.field-hint { margin: 4px 0 0; color: #888; font-size: 12px; }
.import-text { min-height: 160px; font-family: Consolas, "Courier New", monospace; line-height: 1.5; }
.preview-wrap { max-height: 170px; overflow: auto; border: 1px solid #eee; border-radius: 4px; }
.preview-wrap .table { font-size: 12px; }
.overlay { position: fixed; inset: 0; background: rgba(0, 0, 0, 0.45); display: none; align-items: center; justify-content: center; z-index: 200; }
.overlay.show { display: flex; }
.modal { background: #fff; border-radius: 8px; padding: 18px 22px; width: 860px; max-width: 94vw; max-height: 88vh; overflow: auto; }
.modal h3 { margin: 0 0 6px; font-size: 17px; }
.modal-actions { display: flex; gap: 10px; justify-content: flex-end; margin-top: 14px; flex-wrap: wrap; }
.import-stats { display: flex; flex-wrap: wrap; gap: 10px; margin: 10px 0; }
.import-stat { background: #f6f9ff; border: 1px solid #dbe8fb; border-radius: 6px; padding: 8px 14px; min-width: 86px; }
.import-stat b { display: block; font-size: 20px; color: #1a4f9c; }
.import-stat span { font-size: 12px; color: #666; }
.detail-grid { display: grid; grid-template-columns: repeat(auto-fill, minmax(210px, 1fr)); gap: 10px 16px; margin: 12px 0; }
.detail-grid dt { color: #888; font-size: 12px; }
.detail-grid dd { margin: 2px 0 0; font-weight: 500; word-break: break-all; }
.menu-tag { margin: 2px 4px 2px 0; }
.menu-tag.off { background: #f1f1f1; color: #888; }
#printArea { display: none; }
@media print {
  :global(.navbar), .container, .overlay { display: none !important; }
  #printArea { display: block !important; padding: 10mm; }
  #printArea h2 { font-size: 20px; margin: 0 0 10px; }
  #printArea table { width: 100%; border-collapse: collapse; font-size: 12px; }
  #printArea th, #printArea td { border: 1px solid #666; padding: 5px 6px; text-align: left; }
}
</style>
