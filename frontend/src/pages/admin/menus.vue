<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { del, get, post, put } from '@/api/http'

const roleLabels = {
  all: '所有角色',
  teacher: '老师（管理员）',
  student: '学生'
}
const roleOptions = [
  { value: 'all', label: '所有角色（共用）' },
  { value: 'teacher', label: '老师（管理员）' },
  { value: 'student', label: '学生' }
]
const menus = ref([])
const menusLoaded = ref(false)
const summary = ref(null)
const summaryReady = ref(false)
const roleFilter = ref('')
const editVisible = ref(false)
const printTime = ref('')
const editForm = reactive({
  id: '',
  name: '',
  path: '',
  role: 'all',
  sort: 0,
  visible: '1'
})

const editTitle = computed(() => (editForm.id ? '编辑菜单 #' + editForm.id : '新增菜单'))
const filteredMenus = computed(() => {
  if (!roleFilter.value) return menus.value
  return menus.value.filter((item) => item.role === roleFilter.value)
})
const summaryCards = computed(() => {
  const s = summary.value
  if (!s) return []
  const roles = s.roles || []
  const teacher = roles.find((item) => item.role === 'teacher') || {}
  const student = roles.find((item) => item.role === 'student') || {}
  return [
    { label: '菜单总数', value: s.totalMenuCount || 0 },
    { label: '显示中的菜单', value: s.visibleMenuCount || 0 },
    { label: '共用菜单', value: s.common ? s.common.menuCount : 0 },
    { label: '老师账号数', value: teacher.userCount || 0 },
    { label: '学生账号数', value: student.userCount || 0 }
  ]
})

function labelOf(role) {
  return roleLabels[role] || role
}

async function loadMenus() {
  try {
    const res = await get('/api/admin/menus')
    if (res.code !== 200) return
    menus.value = res.data || []
    menusLoaded.value = true
  } catch (error) {
    return
  }
}

async function loadSummary() {
  try {
    const res = await get('/api/admin/permissions/summary')
    if (res.code !== 200) return
    summary.value = res.data || null
    summaryReady.value = true
  } catch (error) {
    return
  }
}

function findMenu(id) {
  return menus.value.find((item) => item.id === id) || null
}

function openEdit(id) {
  const m = id === 0 ? null : findMenu(id)
  editForm.id = m ? String(m.id) : ''
  editForm.name = m ? m.name : ''
  editForm.path = m ? m.path : ''
  editForm.role = m ? m.role : 'all'
  editForm.sort = m ? m.sort : 0
  editForm.visible = m ? String(m.visible) : '1'
  editVisible.value = true
}

function closeEdit() {
  editVisible.value = false
}

async function saveMenu() {
  const id = editForm.id
  const name = editForm.name.trim()
  const path = editForm.path.trim()
  if (!name || !path) {
    ElMessage.warning('名称和路径都要填')
    return
  }
  if (name.length > 50) {
    ElMessage.warning('菜单名称不能超过 50 个字符')
    return
  }
  if (path.length > 200) {
    ElMessage.warning('菜单路径不能超过 200 个字符')
    return
  }
  const body = {
    name: name,
    path: path,
    role: editForm.role,
    sort: Number(editForm.sort || 0),
    visible: Number(editForm.visible)
  }
  const duplicate = menus.value.some((item) => item.role === body.role
    && item.path === body.path
    && String(item.id) !== String(id))
  if (duplicate) {
    ElMessage.warning('该角色下已存在相同路径的菜单')
    return
  }
  try {
    const res = id
      ? await put('/api/admin/menus/' + id, body)
      : await post('/api/admin/menus', body)
    if (res.code !== 200) return
    closeEdit()
    ElMessage.success(id ? '菜单已保存' : '菜单已添加')
    await loadMenus()
    await loadSummary()
  } catch (error) {
    return
  }
}

async function removeMenu(id) {
  if (!window.confirm('确定删除这个菜单吗？')) return
  try {
    const res = await del('/api/admin/menus/' + id)
    if (res.code === 200) {
      ElMessage.success('菜单已删除')
      await loadMenus()
      await loadSummary()
    }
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

function exportMatrix() {
  const lines = ['菜单ID,菜单名称,路径,可见角色,排序,显示,老师（管理员）,学生']
  for (const m of menus.value) {
    const teacher = m.role === 'teacher' || m.role === 'all' ? '是' : ''
    const student = m.role === 'student' || m.role === 'all' ? '是' : ''
    lines.push([
      m.id,
      m.name,
      m.path,
      labelOf(m.role),
      m.sort,
      m.visible === 1 ? '显示' : '隐藏',
      teacher,
      student
    ].map(csvCell).join(','))
  }
  const blob = new Blob(['\uFEFF' + lines.join('\r\n')], { type: 'text/csv;charset=utf-8' })
  const url = URL.createObjectURL(blob)
  const a = document.createElement('a')
  a.href = url
  a.download = '角色权限对照表.csv'
  document.body.appendChild(a)
  a.click()
  a.remove()
  window.setTimeout(() => URL.revokeObjectURL(url), 1000)
}

function printRoleCard() {
  printTime.value = new Date().toLocaleString('zh-CN', { hour12: false })
  window.print()
}

onMounted(() => {
  loadMenus()
  loadSummary()
})
</script>

<template>
  <div class="container">
    <h1 class="page-title">菜单管理</h1>
    <p class="page-desc">系统只保留老师与学生两种角色，老师即管理员；菜单角色控制左侧菜单显示，接口权限由账号角色决定。</p>

    <div class="grid" id="menuStatCards" v-if="summaryReady && summary">
      <div v-for="card in summaryCards" :key="card.label" class="card" style="margin-bottom:0;">
        <h2 style="margin-bottom:4px;">{{ card.value }}</h2>
        <p class="muted" style="margin:0;">{{ card.label }}</p>
      </div>
    </div>

    <div class="card" v-if="summaryReady && summary">
      <h2>角色权限概览</h2>
      <div class="table-wrap">
        <table class="table">
          <thead>
          <tr><th>角色</th><th>用户数</th><th>启用用户</th><th>专属菜单</th><th>可见菜单（含共用）</th><th>显示中的菜单</th><th>成功登录次数</th><th>今日登录</th></tr>
          </thead>
          <tbody>
            <tr v-for="r in summary.roles || []" :key="r.role">
              <td>{{ r.label }}</td>
              <td>{{ r.userCount }}</td>
              <td>{{ r.activeUserCount }}</td>
              <td>{{ r.ownMenuCount }}</td>
              <td>{{ r.menuCount }}</td>
              <td>{{ r.visibleMenuCount }}</td>
              <td>{{ r.loginCount }}</td>
              <td>{{ r.todayLogin }}</td>
            </tr>
            <tr v-if="summary.common">
              <td>{{ summary.common.label }}</td>
              <td>—</td>
              <td>—</td>
              <td>{{ summary.common.menuCount }}</td>
              <td>{{ summary.common.menuCount }}</td>
              <td>{{ summary.common.visibleMenuCount }}</td>
              <td>—</td>
              <td>—</td>
            </tr>
          </tbody>
        </table>
      </div>
      <div class="role-cards">
        <div class="role-card" v-for="r in summary.roles || []" :key="'role-card-' + r.role">
          <h3>{{ r.label }} <span class="muted" style="font-weight:normal;">{{ r.menuCount }} 个可见菜单</span></h3>
          <div class="menu-chips">
            <span v-for="m in r.menus || []" :key="m.id" class="tag" :class="{ off: m.visible !== 1 }">{{ m.name }}<template v-if="m.visible !== 1">（隐藏）</template></span>
            <span v-if="!r.menus || !r.menus.length" class="muted">还没有分配菜单</span>
          </div>
        </div>
      </div>
      <div class="overview-actions">
        <button class="btn" @click="exportMatrix">导出角色权限对照表</button>
        <button class="btn" @click="printRoleCard">打印角色权限卡</button>
      </div>
    </div>

    <div class="card">
      <h2>左侧菜单</h2>
      <div class="menu-toolbar">
        <button class="btn btn-primary" @click="openEdit(0)">新增菜单</button>
        <div class="role-filter">
          <label for="roleFilter">按角色筛选</label>
          <select class="input" id="roleFilter" v-model="roleFilter">
            <option value="">全部角色</option>
            <option v-for="item in roleOptions" :key="item.value" :value="item.value">{{ item.label }}</option>
          </select>
        </div>
        <span class="muted">共 {{ filteredMenus.length }} 个菜单</span>
      </div>
      <div class="table-wrap">
        <table class="table">
          <thead>
          <tr><th>ID</th><th>名称</th><th>路径</th><th>角色</th><th>排序</th><th>显示</th><th>操作</th></tr>
          </thead>
          <tbody id="menuBody">
            <tr v-for="m in filteredMenus" :key="m.id">
              <td>{{ m.id }}</td>
              <td>{{ m.name }}</td>
              <td>{{ m.path }}</td>
              <td>{{ labelOf(m.role) }}</td>
              <td>{{ m.sort }}</td>
              <td>{{ m.visible === 1 ? '显示' : '隐藏' }}</td>
              <td class="nowrap"><button class="btn btn-sm" @click="openEdit(m.id)">编辑</button> <button class="btn btn-sm btn-danger" @click="removeMenu(m.id)">删除</button></td>
            </tr>
            <tr v-if="menusLoaded && !filteredMenus.length"><td colspan="7" class="muted">暂无菜单</td></tr>
          </tbody>
        </table>
      </div>
    </div>

    <div class="card" id="editCard" :style="{ display: editVisible ? 'block' : 'none' }">
      <h2 id="editTitle">{{ editTitle }}</h2>
      <input type="hidden" id="editId" v-model="editForm.id">
      <div class="edit-grid">
        <div class="form-row">
          <label>名称</label>
          <input class="input" id="editName" type="text" maxlength="50" v-model="editForm.name">
        </div>
        <div class="form-row">
          <label>路径</label>
          <input class="input" id="editPath" type="text" maxlength="200" placeholder="例如：/admin/users.html" v-model="editForm.path">
        </div>
        <div class="form-row">
          <label>角色</label>
          <select class="input" id="editRole" v-model="editForm.role">
            <option v-for="item in roleOptions" :key="item.value" :value="item.value">{{ item.value }}（{{ item.label }}）</option>
          </select>
          <p class="field-hint">同一角色下菜单路径不能重复；不同角色可以共用同一路径。</p>
        </div>
        <div class="form-row">
          <label>排序（小在前）</label>
          <input class="input" id="editSort" type="number" v-model="editForm.sort">
        </div>
        <div class="form-row">
          <label>是否显示</label>
          <select class="input" id="editVisible" v-model="editForm.visible">
            <option value="1">显示</option>
            <option value="0">隐藏</option>
          </select>
        </div>
      </div>
      <div style="margin-top:14px;display:flex;gap:10px;">
        <button class="btn btn-primary" @click="saveMenu">保存</button>
        <button class="btn" @click="closeEdit">取消</button>
      </div>
    </div>
  </div>

  <div id="printArea">
    <h2>角色权限卡</h2>
    <p>打印时间：{{ printTime }}</p>
    <div class="print-card" v-for="r in summary ? summary.roles || [] : []" :key="'print-' + r.role">
      <h3>{{ r.label }}</h3>
      <p>用户 {{ r.userCount }} 人（启用 {{ r.activeUserCount }} 人）　菜单 {{ r.menuCount }} 个（显示 {{ r.visibleMenuCount }} 个）　成功登录 {{ r.loginCount }} 次</p>
      <ul class="print-menus">
        <li v-for="m in r.menus || []" :key="m.id">{{ m.name }} <template v-if="m.visible !== 1">（隐藏）</template> <small>{{ m.path }}</small></li>
      </ul>
    </div>
    <p>说明：老师即管理员；菜单角色只控制左侧菜单显示，接口权限由账号角色决定。</p>
  </div>
</template>

<style scoped>
.table-wrap { overflow-x: auto; margin-top: 12px; }
.table-wrap .table { min-width: 820px; }
.role-cards { display: grid; grid-template-columns: repeat(auto-fit, minmax(300px, 1fr)); gap: 12px; margin-top: 12px; }
.role-card { background: #f6f9ff; border: 1px solid #dbe8fb; border-radius: 6px; padding: 10px 12px; }
.role-card h3 { margin: 0 0 8px; font-size: 14px; }
.menu-chips { display: flex; flex-wrap: wrap; gap: 6px; }
.tag.off { background: #f1f1f1; color: #888; }
.overview-actions { display: flex; gap: 10px; flex-wrap: wrap; margin-top: 12px; }
.menu-toolbar { display: flex; gap: 12px; align-items: flex-end; flex-wrap: wrap; }
.role-filter { min-width: 180px; }
.role-filter label { display: block; margin-bottom: 5px; color: #444; font-size: 13px; }
.menu-toolbar .muted { padding-bottom: 9px; }
.btn-sm { padding: 4px 9px; font-size: 12px; }
.btn-danger { background: #fff0f0; border-color: #e5b4b4; color: #a33; }
.nowrap { white-space: nowrap; }
.edit-grid { display: grid; grid-template-columns: repeat(auto-fill, minmax(230px, 1fr)); gap: 12px 16px; }
.edit-grid .form-row { margin-bottom: 0; }
.field-hint { margin: 4px 0 0; color: #888; font-size: 12px; }
#printArea { display: none; }
@media print {
  :global(.navbar), .container { display: none !important; }
  #printArea { display: block !important; padding: 10mm; }
  #printArea h2 { font-size: 20px; margin: 0 0 6px; }
  #printArea h3 { font-size: 16px; margin: 0 0 4px; }
  .print-card { border: 1px solid #666; border-radius: 6px; padding: 10px 14px; margin: 10px 0; }
  .print-menus { columns: 2; padding-left: 18px; margin: 6px 0 0; }
  .print-menus li { margin-bottom: 3px; font-size: 13px; }
  .print-menus small { color: #555; }
}
</style>
