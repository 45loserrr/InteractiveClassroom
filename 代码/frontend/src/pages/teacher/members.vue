<script setup>
import { computed, nextTick, onMounted, reactive, ref } from 'vue'
import { del, get, post, put } from '@/api/http'
import { getLoginUser } from '@/utils/auth'
import { escapeHtml } from '@/utils/format'
import { allRows, csv, htmlTable, transfer, url } from '@/utils/m1'
import '@/assets/m1.css'

const user = getLoginUser()
const roles = { student: '学生', assistant: '助教', audit: '旁听' }
const sources = { manual: '手工添加', import: 'CSV 导入', code: '口令入课', roster: '名单导入' }
const headings = ['学号', '姓名', '课堂昵称', '账号', '绑定状态', '角色', '来源', '加入时间', '课堂活动']
const actionLabels = ['详情', '编辑', '移出']

const filters = reactive({ classroomId: '', studentNo: '', name: '', role: '', source: '', sortBy: 'studentNo' })
const classrooms = ref([])
const classroomLoaded = ref(false)
const emptyClassroomText = computed(() => (classroomLoaded.value && !classrooms.value.length ? '暂无课堂，请先建课' : '请选择课堂'))
const notice = ref('')
const noticeError = ref(false)
const summary = ref(null)
const pageMembers = ref([])
const pager = ref(null)
const loaded = ref(false)
const importErrors = ref([])
const currentPage = ref(1)
const busyKeys = reactive(new Set())

const memberEditorRef = ref(null)
const memberDetailsRef = ref(null)
const editingRow = ref(null)
const editorForm = reactive({ studentNo: '', studentName: '', username: '', nickname: '', role: 'student' })
const editorTitle = computed(() => (editingRow.value ? '编辑课堂成员' : '添加成员'))
const detailRows = ref([])
const printHtml = ref('')

let requestVersion = 0

function setNotice(text, error = false) {
  notice.value = text || ''
  noticeError.value = error
}

async function runBusy(key, action) {
  if (busyKeys.has(key)) return
  busyKeys.add(key)
  try {
    await action()
  } finally {
    busyKeys.delete(key)
  }
}

function percent(count, total) {
  return total ? (100 * count / total).toFixed(1) + '%' : '0%'
}

const metrics = computed(() => {
  const data = summary.value
  if (!data) return []
  return [
    { label: '成员总数', value: data.total },
    { label: '账号绑定率', value: percent(data.bound, data.total), count: data.bound },
    { label: '互动活跃率', value: percent(data.active, data.total), count: data.active },
    { label: '手工添加', value: data.manual, count: data.manual },
    { label: 'CSV 导入', value: data.imported, count: data.imported },
    { label: '口令入课', value: data.code, count: data.code }
  ]
})

const pageInfo = computed(() => {
  const data = pager.value
  if (!data) return ''
  const lastPage = Math.max(1, Math.ceil(data.total / data.pageSize))
  return '第 ' + data.page + ' / ' + lastPage + ' 页，共 ' + data.total + ' 条'
})

const previousDisabled = computed(() => !pager.value || pager.value.page <= 1)

const nextDisabled = computed(() => {
  const data = pager.value
  if (!data) return true
  const lastPage = Math.max(1, Math.ceil(data.total / data.pageSize))
  return data.page >= lastPage
})

function memberCells(row) {
  return [row.studentNo, row.studentName, row.nickname, row.username, row.userId ? '已绑定' : '待绑定',
    roles[row.role] || row.role, sources[row.source] || row.source, row.joinTime, row.active ? '有记录' : '暂无']
}

async function loadClassrooms() {
  let result
  try {
    result = await get(url('/api/classroom/list', { teacherId: user.userId }))
  } catch (error) {
    return false
  }
  const list = Array.isArray(result.data) ? result.data : []
  classrooms.value = list
  classroomLoaded.value = true
  const saved = localStorage.getItem('classroomId')
  if (list.some(item => String(item.id) === saved)) {
    filters.classroomId = saved
  } else if (!filters.classroomId && list.length) {
    filters.classroomId = String(list[0].id)
  }
  return true
}

async function reload(page = 1) {
  if (!filters.classroomId) return
  const version = ++requestVersion
  const parameters = { ...filters }
  const [result, stats] = await Promise.allSettled([
    get(url('/api/member/list', { ...parameters, page })),
    get(url('/api/member/summary', { classroomId: parameters.classroomId }))
  ])
  if (version !== requestVersion) return
  if (stats.status === 'fulfilled') summary.value = stats.value.data
  if (result.status !== 'fulfilled') return
  currentPage.value = result.value.data.page
  pageMembers.value = result.value.data.rows
  pager.value = result.value.data
  loaded.value = true
}

function handleSearch() {
  reload()
}

function handleClassroomChange() {
  importErrors.value = []
  setNotice('')
  reload()
}

function previousPage() {
  reload(currentPage.value - 1)
}

function nextPage() {
  reload(currentPage.value + 1)
}

function openEditor(row) {
  editingRow.value = row || null
  Object.assign(editorForm, {
    studentNo: '',
    studentName: '',
    username: '',
    nickname: row?.nickname || '',
    role: row?.role || 'student'
  })
  memberEditorRef.value?.showModal()
}

function addMember() {
  if (!filters.classroomId) {
    setNotice('请先选择课堂', true)
    return
  }
  openEditor()
}

function closeMemberEditor() {
  memberEditorRef.value?.close()
}

async function saveMember() {
  await runBusy('save-member', async () => {
    const editing = editingRow.value
    const classroomId = Number(filters.classroomId)
    const payload = editing
      ? { username: editorForm.username, nickname: editorForm.nickname, role: editorForm.role, classroomId }
      : {
          studentNo: editorForm.studentNo,
          studentName: editorForm.studentName,
          username: editorForm.username,
          nickname: editorForm.nickname,
          role: editorForm.role,
          classroomId
        }
    let result
    try {
      result = editing ? await put('/api/member/' + editing.id, payload) : await post('/api/member', payload)
    } catch (error) {
      return
    }
    memberEditorRef.value?.close()
    setNotice(result.msg)
    await reload()
  })
}

async function handleRowAction(action, row) {
  if (action === '编辑') {
    openEditor(row)
    return
  }
  const endpoint = url('/api/member/' + row.id, { classroomId: filters.classroomId })
  await runBusy('member-' + row.id + '-' + action, async () => {
    if (action === '移出') {
      if (!confirm('移出这位成员？历史签到和答题记录会保留。')) return
      try {
        const result = await del(endpoint)
        setNotice(result.msg)
        await reload()
      } catch (error) {
        return
      }
      return
    }
    let result
    try {
      result = await get(endpoint)
    } catch (error) {
      return
    }
    const { member, activity } = result.data
    const rows = headings.map((heading, index) => [heading, memberCells(member)[index]])
    rows.push(['历史签到', activity.checkins], ['答题次数', activity.answers], ['答对次数', activity.correctAnswers])
    detailRows.value = rows
    memberDetailsRef.value?.showModal()
  })
}

function downloadTemplate() {
  csv('课堂成员模板.csv', ['学号', '姓名', '账号', '角色', '课堂昵称'], [])
}

function downloadImportErrors() {
  csv('课堂成员导入错误.csv', ['记录行', '学号', '原因'], importErrors.value.map(row => [row.row, row.studentNo, row.reason]))
}

async function importMembers(event) {
  if (!filters.classroomId) {
    setNotice('请先选择课堂', true)
    return
  }
  if (!confirm('导入该课堂的名单？重复条目会列入错误清单。')) return
  const form = event.target
  await runBusy('import-members', async () => {
    const targetClassroom = filters.classroomId
    const result = await transfer(url('/api/member/import', { classroomId: targetClassroom }), 'POST', new FormData(form))
    if (targetClassroom !== filters.classroomId) return
    if (result.code !== 200) {
      setNotice(result.msg, true)
      return
    }
    const report = result.data
    importErrors.value = report.errors
    setNotice('共 ' + report.total + ' 条，添加 ' + report.inserted + ' 条，跳过 ' + report.skipped + ' 条。')
    form.reset()
    await reload()
  })
}

function classroomName() {
  const found = classrooms.value.find(item => String(item.id) === filters.classroomId)
  return found ? found.name : ''
}

async function printDocument(title, content) {
  printHtml.value = '<h1>' + escapeHtml(title) + '</h1>' + content
  await nextTick()
  window.print()
}

async function handleExport(mode) {
  if (!filters.classroomId) {
    setNotice('请先选择课堂', true)
    return
  }
  const name = classroomName()
  await runBusy('member-' + mode, async () => {
    const rows = await allRows('/api/member/list', { ...filters })
    if (!rows) return
    if (mode === 'csv') {
      csv('课堂成员.csv', headings, rows.map(memberCells))
      return
    }
    if (mode === 'roster') {
      await printDocument(name + '花名册', htmlTable(headings, rows.map(memberCells)))
      return
    }
    const seats = rows.map((row, index) => '<div>' + (index + 1) + ' 号<br>' +
      escapeHtml(row.studentName) + '<br>' + escapeHtml(row.studentNo || '—') + '</div>').join('')
    await printDocument(name + '座次表', seats ? '<div class="m1-seats">' + seats + '</div>' : '<p>暂无数据</p>')
  })
}

onMounted(async () => {
  const ready = await loadClassrooms()
  if (ready) await reload()
})
</script>

<template>
  <main class="container">
    <div class="m1-workspace">
      <h1 class="page-title">课堂成员</h1>
      <form class="card" id="memberFilters" @submit.prevent="handleSearch">
        <div class="grid">
          <div class="form-row"><label for="classroomId">课堂</label><select class="input" id="classroomId" name="classroomId" required v-model="filters.classroomId" @change="handleClassroomChange"><option value="">{{ emptyClassroomText }}</option><option v-for="item in classrooms" :key="item.id" :value="String(item.id)">{{ item.name }}</option></select></div>
          <div class="form-row"><label for="studentNo">学号</label><input class="input" id="studentNo" name="studentNo" maxlength="50" v-model="filters.studentNo"></div>
          <div class="form-row"><label for="memberName">姓名或课堂昵称</label><input class="input" id="memberName" name="name" maxlength="50" v-model="filters.name"></div>
          <div class="form-row"><label for="memberRole">角色</label><select class="input" id="memberRole" name="role" v-model="filters.role"><option value="">全部</option><option value="student">学生</option><option value="assistant">助教</option><option value="audit">旁听</option></select></div>
          <div class="form-row"><label for="memberSource">来源</label><select class="input" id="memberSource" name="source" v-model="filters.source"><option value="">全部</option><option value="manual">手工添加</option><option value="import">CSV 导入</option><option value="code">口令入课</option></select></div>
          <div class="form-row"><label for="sortBy">排序</label><select class="input" id="sortBy" name="sortBy" v-model="filters.sortBy"><option value="studentNo">学号</option><option value="name">姓名</option><option value="joined">最新加入</option></select></div>
        </div>
        <div class="m1-actions"><button class="btn btn-primary" type="submit">查询</button></div>
      </form>
      <section class="card" aria-label="成员操作">
        <div class="m1-actions">
          <button id="addMember" class="btn btn-primary" type="button" @click="addMember">添加成员</button>
          <button id="exportMembers" class="btn" type="button" :disabled="busyKeys.has('member-csv')" @click="handleExport('csv')">导出名单</button>
          <button id="printRoster" class="btn" type="button" :disabled="busyKeys.has('member-roster')" @click="handleExport('roster')">打印花名册</button>
          <button id="printSeats" class="btn" type="button" :disabled="busyKeys.has('member-seats')" @click="handleExport('seats')">打印座次表</button>
        </div>
        <form class="m1-actions" id="importMembers" @submit.prevent="importMembers">
          <label for="memberCsv">导入 UTF-8 CSV</label>
          <input id="memberCsv" name="file" type="file" accept=".csv,text/csv" required>
          <button class="btn" type="submit" :disabled="busyKeys.has('import-members')">导入名单</button>
          <button id="downloadTemplate" type="button" class="btn" @click="downloadTemplate">下载模板</button>
          <button id="downloadImportErrors" type="button" class="btn" :hidden="!importErrors.length" @click="downloadImportErrors">下载错误清单</button>
        </form>
        <p id="memberNotice" class="notice" :class="{ 'notice-error': noticeError }" role="status" :hidden="!notice">{{ notice }}</p>
        <dl id="memberMetrics" class="m1-metrics">
          <div v-for="metric in metrics" :key="metric.label">
            <dt>{{ metric.label }}</dt>
            <dd>{{ metric.value }}<progress v-if="metric.count != null" :aria-label="metric.label" :title="metric.count + ' / ' + summary.total" :max="Math.max(summary.total, 1)" :value="metric.count"></progress></dd>
          </div>
        </dl>
      </section>
      <section class="card" aria-labelledby="membersTitle">
        <h2 id="membersTitle">成员名单</h2>
        <div class="m1-table-wrap">
          <table class="table">
            <thead><tr><th>学号</th><th>姓名</th><th>课堂昵称</th><th>账号</th><th>角色</th><th>来源</th><th>加入时间</th><th>操作</th></tr></thead>
            <tbody id="membersBody">
              <template v-if="pageMembers.length">
                <tr v-for="row in pageMembers" :key="row.id">
                  <td>{{ row.studentNo || '—' }}</td>
                  <td>{{ row.studentName || '—' }}</td>
                  <td>{{ row.nickname || '—' }}</td>
                  <td>{{ (row.username || '—') + (row.userId ? '（已绑定）' : '（待绑定）') }}</td>
                  <td>{{ roles[row.role] || row.role || '—' }}</td>
                  <td>{{ sources[row.source] || row.source || '—' }}</td>
                  <td>{{ row.joinTime || '—' }}</td>
                  <td><button v-for="label in actionLabels" :key="label" class="btn" :data-action="label" :data-id="row.id" :disabled="busyKeys.has('member-' + row.id + '-' + label)" @click="handleRowAction(label, row)">{{ label }}</button></td>
                </tr>
              </template>
              <tr v-else><td colspan="8" class="m1-empty">{{ loaded ? '暂无数据' : '请选择课堂' }}</td></tr>
            </tbody>
          </table>
        </div>
        <div class="m1-actions"><button id="previousPage" class="btn" :disabled="previousDisabled" @click="previousPage">上一页</button><span id="pageInfo">{{ pageInfo }}</span><button id="nextPage" class="btn" :disabled="nextDisabled" @click="nextPage">下一页</button></div>
      </section>
    </div>
    <section id="m1Print" class="m1-print" v-html="printHtml"></section>
  </main>
  <dialog id="memberEditor" class="m1-dialog" ref="memberEditorRef">
    <h2 id="memberEditorTitle">{{ editorTitle }}</h2>
    <form id="memberForm" @submit.prevent="saveMember">
      <div id="memberIdentity" :hidden="editingRow != null">
        <div class="form-row"><label for="editStudentNo">学号</label><input class="input" id="editStudentNo" name="studentNo" maxlength="50" required :disabled="editingRow != null" v-model="editorForm.studentNo"></div>
        <div class="form-row"><label for="editName">姓名</label><input class="input" id="editName" name="studentName" maxlength="50" required :disabled="editingRow != null" v-model="editorForm.studentName"></div>
        <div class="form-row"><label for="editUsername">平台账号（选填，默认与学号一致）</label><input class="input" id="editUsername" name="username" maxlength="50" v-model="editorForm.username"></div>
      </div>
      <div class="form-row"><label for="editNickname">课堂昵称</label><input class="input" id="editNickname" name="nickname" maxlength="50" v-model="editorForm.nickname"></div>
      <div class="form-row"><label for="editRole">课堂角色</label><select class="input" id="editRole" name="role" v-model="editorForm.role"><option value="student">学生</option><option value="assistant">助教</option><option value="audit">旁听</option></select></div>
      <div class="m1-actions"><button class="btn btn-primary" type="submit" :disabled="busyKeys.has('save-member')">保存</button><button class="btn" type="button" id="cancelMemberEdit" @click="closeMemberEditor">取消</button></div>
    </form>
  </dialog>
  <dialog id="memberDetails" class="m1-dialog" ref="memberDetailsRef">
    <h2>成员详情</h2>
    <div id="memberDetailsContent">
      <table v-if="detailRows.length" class="table">
        <thead><tr><th scope="col">项目</th><th scope="col">记录</th></tr></thead>
        <tbody>
          <tr v-for="(item, index) in detailRows" :key="index"><td>{{ item[0] }}</td><td>{{ item[1] }}</td></tr>
        </tbody>
      </table>
    </div>
    <form method="dialog" class="m1-actions"><button class="btn">关闭</button></form>
  </dialog>
</template>
