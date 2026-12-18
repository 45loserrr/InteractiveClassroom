<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import { del, get, post, put } from '@/api/http'

const filters = reactive({
  keyword: '',
  role: '',
  status: ''
})
const logKeyword = ref('')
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
  todayFail: 0
})
const editVisible = ref(false)
const editForm = reactive({
  id: '',
  username: '',
  password: '',
  realName: '',
  role: 'student',
  status: '1'
})

const editTitle = computed(() => (editForm.id ? '编辑用户 #' + editForm.id : '新增用户'))

const statCards = computed(() => {
  if (!statsReady.value) {
    return []
  }
  const d = stats
  return [
    { label: '用户总数', value: d.userCount },
    { label: '老师', value: d.teacherCount },
    { label: '学生', value: d.studentCount },
    { label: '当前在线', value: d.onlineCount },
    { label: '今日登录', value: d.todayLogin },
    { label: '今日失败', value: d.todayFail }
  ]
})

async function loadStats() {
  try {
    const res = await get('/api/admin/stats')
    if (res.code !== 200) return
    const d = res.data || {}
    stats.userCount = d.userCount
    stats.teacherCount = d.teacherCount
    stats.studentCount = d.studentCount
    stats.onlineCount = d.onlineCount
    stats.todayLogin = d.todayLogin
    stats.todayFail = d.todayFail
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
    let url = '/api/admin/users?keyword=' + encodeURIComponent(keyword)
    if (role) url += '&role=' + role
    if (status !== '') url += '&status=' + status
    const res = await get(url)
    if (res.code !== 200) return
    users.value = res.data || []
    usersLoaded.value = true
  } catch (error) {
    return
  }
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
  editVisible.value = true
}

function closeEdit() {
  editVisible.value = false
}

async function saveUser() {
  const id = editForm.id
  const body = {
    username: editForm.username.trim(),
    password: editForm.password,
    realName: editForm.realName.trim(),
    role: editForm.role,
    status: Number(editForm.status)
  }
  if (!body.username || (!id && !body.password)) {
    window.alert(id ? '账号不能为空' : '账号和初始密码都要填')
    return
  }
  try {
    const res = id
      ? await put('/api/admin/users/' + id, body)
      : await post('/api/admin/users', body)
    if (res.code !== 200) return
    closeEdit()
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
    if (res.code === 200) window.alert('密码已重置')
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
    if (res.code === 200) await loadUsers()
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
    if (res.code === 200) await loadUsers()
  } catch (error) {
    return
  }
}

async function loadLogs() {
  try {
    const keyword = logKeyword.value.trim()
    const res = await get('/api/admin/logs?keyword=' + encodeURIComponent(keyword))
    if (res.code !== 200) return
    logs.value = res.data || []
    logsLoaded.value = true
  } catch (error) {
    return
  }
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

function exportUsers() {
  const lines = ['账号,姓名,角色,状态']
  for (let i = 0; i < users.value.length; i++) {
    const u = users.value[i]
    lines.push([u.username, u.realName, u.role, u.status === 1 ? '正常' : '禁用'].join(','))
  }
  const blob = new Blob(['\uFEFF' + lines.join('\n')], { type: 'text/csv;charset=utf-8' })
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

    <div class="grid" id="statCards">
      <div v-for="card in statCards" :key="card.label" class="card" style="margin-bottom:0;">
        <h2 style="margin-bottom:4px;">{{ card.value }}</h2>
        <p class="muted" style="margin:0;">{{ card.label }}</p>
      </div>
    </div>

    <div class="card">
      <h2>账号列表</h2>
      <div class="form-row" style="display:flex;flex-wrap:wrap;gap:10px;align-items:flex-end;">
        <div style="min-width:200px;">
          <label for="keyword">关键词（账号/姓名）</label>
          <input class="input" id="keyword" type="text" placeholder="例如：stu" v-model="filters.keyword">
        </div>
        <div style="min-width:130px;">
          <label for="roleFilter">角色</label>
          <select class="input" id="roleFilter" v-model="filters.role">
            <option value="">全部</option>
            <option value="teacher">老师</option>
            <option value="student">学生</option>
          </select>
        </div>
        <div style="min-width:130px;">
          <label for="statusFilter">状态</label>
          <select class="input" id="statusFilter" v-model="filters.status">
            <option value="">全部</option>
            <option value="1">正常</option>
            <option value="0">禁用</option>
          </select>
        </div>
        <button class="btn btn-primary" @click="loadUsers">查询</button> <button class="btn" @click="openAdd">新增用户</button> <button class="btn" @click="exportUsers">导出 CSV</button> <button class="btn" @click="printPage">打印</button>
      </div>

      <table class="table" style="margin-top:12px;">
        <thead>
        <tr>
          <th>ID</th><th>账号</th><th>姓名</th><th>角色</th><th>状态</th><th>操作</th>
        </tr>
        </thead>
        <tbody id="userBody">
          <tr v-for="u in users" :key="u.id">
            <td>{{ u.id }}</td>
            <td>{{ u.username }}</td>
            <td>{{ u.realName }}</td>
            <td>{{ u.role === 'teacher' ? '老师' : '学生' }}</td>
            <td><span v-if="u.status === 1" class="tag">正常</span><span v-else class="tag" style="color:#a33;background:#fff0f0;">禁用</span></td>
            <td><button class="btn" @click="openEdit(u.id)">编辑</button> <button class="btn" @click="resetPassword(u.id)">重置密码</button> <button class="btn" @click="toggleStatus(u.id, u.status)">{{ u.status === 1 ? '禁用' : '启用' }}</button> <button class="btn" @click="removeUser(u.id)">删除</button></td>
          </tr>
          <tr v-if="usersLoaded && !users.length"><td colspan="6" class="muted">没有匹配的用户</td></tr>
        </tbody>
      </table>
      <p class="notice" id="userTip" hidden></p>
    </div>

    <div class="card" id="editCard" :style="{ display: editVisible ? 'block' : 'none' }">
      <h2 id="editTitle">{{ editTitle }}</h2>
      <input type="hidden" id="editId" v-model="editForm.id">
      <div class="grid">
        <div class="form-row">
          <label>账号</label>
          <input class="input" id="editUsername" type="text" maxlength="50" v-model="editForm.username" :disabled="!!editForm.id">
        </div>
        <div class="form-row">
          <label id="pwdLabel">初始密码</label>
          <input class="input" id="editPassword" type="password" maxlength="20" v-model="editForm.password">
        </div>
        <div class="form-row">
          <label>真实姓名</label>
          <input class="input" id="editRealName" type="text" maxlength="50" v-model="editForm.realName">
        </div>
        <div class="form-row">
          <label>角色</label>
          <select class="input" id="editRole" v-model="editForm.role">
            <option value="student">学生</option>
            <option value="teacher">老师</option>
          </select>
        </div>
        <div class="form-row">
          <label>状态</label>
          <select class="input" id="editStatus" v-model="editForm.status">
            <option value="1">正常</option>
            <option value="0">禁用</option>
          </select>
        </div>
      </div>
      <button class="btn btn-primary" @click="saveUser">保存</button> <button class="btn" @click="closeEdit">取消</button>
      <p class="notice" id="editTip" hidden></p>
    </div>

    <div class="card">
      <h2>登录日志</h2>
      <div class="form-row" style="display:flex;gap:10px;align-items:flex-end;">
        <div style="min-width:200px;">
          <label for="logKeyword">账号</label>
          <input class="input" id="logKeyword" type="text" placeholder="例如：teacher" v-model="logKeyword">
        </div>
        <button class="btn btn-primary" @click="loadLogs">查询</button>
      </div>
      <table class="table" style="margin-top:12px;">
        <thead>
        <tr><th>时间</th><th>账号</th><th>结果</th><th>IP</th></tr>
        </thead>
        <tbody id="logBody">
          <tr v-for="(r, index) in logs" :key="index">
            <td>{{ r.loginTime }}</td>
            <td>{{ r.username }}</td>
            <td><span v-if="r.success === 1" class="tag">成功</span><span v-else class="tag" style="color:#a33;background:#fff0f0;">失败</span></td>
            <td>{{ r.ip || '' }}</td>
          </tr>
          <tr v-if="logsLoaded && !logs.length"><td colspan="4" class="muted">暂无日志</td></tr>
        </tbody>
      </table>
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
            <td>{{ r.role === 'teacher' ? '老师' : '学生' }}</td>
          </tr>
          <tr v-if="onlineLoaded && !online.length"><td colspan="3" class="muted">无人在线</td></tr>
        </tbody>
      </table>
    </div>
  </div>
</template>
