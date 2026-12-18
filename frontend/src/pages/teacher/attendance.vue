<script setup>
import { computed, nextTick, onMounted, onUnmounted, reactive, ref } from 'vue'
import { del, get, post, put } from '@/api/http'
import { getLoginUser } from '@/utils/auth'
import { escapeHtml } from '@/utils/format'
import { allRows, csv, htmlTable, url } from '@/utils/m1'
import '@/assets/m1.css'

const user = getLoginUser()
const statuses = { present: '出勤', late: '迟到', excused: '请假', absent: '缺勤' }
const sources = { roster: '名单', code: '口令签到', manual: '教师登记' }
const headings = ['日期', '节次', '学号', '姓名', '状态', '签到时间', '来源']
const exportKeys = { details: 'export-attendance', summary: 'export-summary', print: 'print-attendance' }

const filters = reactive({ classroomId: '', batchId: '', from: '', to: '', student: '', status: '', sortBy: 'date' })
const classrooms = ref([])
const classroomLoaded = ref(false)
const emptyClassroomText = computed(() => (classroomLoaded.value && !classrooms.value.length ? '暂无课堂，请先建课' : '请选择课堂'))
const batches = ref([])
const stats = ref(null)
const pageRows = ref([])
const pager = ref(null)
const loaded = ref(false)
const notice = ref('')
const noticeError = ref(false)
const currentPage = ref(1)
const busyKeys = reactive(new Set())
const wallStatus = ref('选择一个批次后显示实时签到。')
const wallPeople = ref([])
const printHtml = ref('')

const batchEditorRef = ref(null)
const markEditorRef = ref(null)
const editingBatchId = ref(null)
const batchForm = reactive({ lessonNo: '', signDate: '', signType: 'code', durationMinutes: '10' })
const durationRowHidden = ref(false)
const editingRecord = ref(null)
const markBatchId = ref(null)
const markStudent = ref('')
const markStatus = ref('present')
const markMemberId = ref('')
const markMembers = ref([])

let listVersion = 0
let batchesVersion = 0
let wallVersion = 0
let wallTimer = 0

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

const selectedBatch = computed(() => batches.value.find(batch => batch.id === Number(filters.batchId)) || null)
const editBatchDisabled = computed(() => !selectedBatch.value || selectedBatch.value.status === 2)
const closeBatchDisabled = computed(() => !selectedBatch.value || selectedBatch.value.status !== 1)
const deleteBatchDisabled = computed(() => !selectedBatch.value || selectedBatch.value.status === 2)
const markNewDisabled = computed(() => !selectedBatch.value || selectedBatch.value.status === 2)
const batchEditorTitle = computed(() => (editingBatchId.value != null ? '编辑考勤节次' : '新建考勤批次'))

function percentage(value, total) {
  return (total ? (100 * value / total).toFixed(1) : '0.0') + '%'
}

const metrics = computed(() => {
  const data = stats.value
  if (!data) return []
  const present = data.present + data.late
  return [
    { label: '名单人次', value: data.total },
    { label: '出勤率', value: percentage(present, data.total), count: present },
    { label: '迟到率', value: percentage(data.late, data.total), count: data.late },
    { label: '缺勤人次', value: data.absent, count: data.absent },
    { label: '请假人次', value: data.excused, count: data.excused }
  ]
})

const absentRows = computed(() => (stats.value && stats.value.absentRows) || [])
const absentDetailsHidden = computed(() => !stats.value || stats.value.absent === 0)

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

function absentText(row) {
  return [row.signDate, row.lessonNo, row.studentNo, row.studentName].filter(Boolean).join(' · ')
}

function cells(row) {
  const label = statuses[row.status] + (row.batchStatus === 2 ? '（批次作废）' : '')
  return [row.signDate, row.lessonNo, row.studentNo, row.studentName, label, row.signTime, sources[row.source]]
}

function batchLabel(batch) {
  if (batch.status === 2) return '已作废'
  if (batch.status === 0) return '已结束'
  return batch.signType === 'code' ? (batch.codeOpen ? '口令开放' : '口令已过期') : '教师登记'
}

function batchOptionLabel(batch) {
  return [batch.signDate, batch.lessonNo, batchLabel(batch)].join(' · ')
}

function avatarChar(person) {
  return Array.from(person.name || '同')[0]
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
  const version = ++listVersion
  const parameters = { ...filters }
  const [result, summaryResult] = await Promise.allSettled([
    get(url('/api/attendance/records', { ...parameters, page })),
    get(url('/api/attendance/stats', parameters))
  ])
  if (listVersion !== version) return
  if (summaryResult.status === 'fulfilled') stats.value = summaryResult.value.data
  if (result.status !== 'fulfilled') return
  currentPage.value = result.value.data.page
  pageRows.value = result.value.data.rows
  pager.value = result.value.data
  loaded.value = true
}

function handleSearch() {
  reload()
}

function handleClassroomChange() {
  listVersion++
  setNotice('')
  loadBatches()
}

function handleBatchChange() {
  startWall()
  reload()
}

function previousPage() {
  reload(currentPage.value - 1)
}

function nextPage() {
  reload(currentPage.value + 1)
}

function resetWall() {
  clearInterval(wallTimer)
  wallTimer = 0
  wallVersion++
  wallPeople.value = []
  wallStatus.value = '选择一个批次后显示实时签到。'
}

function startWall() {
  resetWall()
  const batchId = Number(filters.batchId)
  if (!batchId) return
  const version = wallVersion
  let pending = false
  const refresh = async () => {
    if (document.hidden || pending) return
    pending = true
    try {
      let result
      try {
        result = await get(url('/api/attendance/wall', { batchId }))
      } catch (error) {
        if (version !== wallVersion) return
        resetWall()
        wallStatus.value = '签到墙加载失败，请重新选择批次。'
        return
      }
      if (version !== wallVersion) return
      const { batch, signed } = result.data
      const progress = [batch.lessonNo, batchLabel(batch), '到场 ' + signed.length + ' 人']
      if (batch.codeOpen) progress.push('口令 ' + batch.code, '有效至 ' + batch.expiresAt)
      wallStatus.value = progress.join(' · ')
      wallPeople.value = signed
    } finally {
      pending = false
    }
  }
  wallTimer = setInterval(refresh, 3000)
  refresh()
}

async function loadBatches(preserveId = '') {
  const version = ++batchesVersion
  batches.value = []
  filters.batchId = ''
  resetWall()
  if (!filters.classroomId) return
  let result
  try {
    result = await get(url('/api/attendance/batch', { classroomId: filters.classroomId }))
  } catch (error) {
    return
  }
  if (batchesVersion !== version) return
  batches.value = result.data
  if (batches.value.some(batch => batch.id === Number(preserveId))) filters.batchId = String(preserveId)
  startWall()
  await reload()
}

function openBatchEditor(batch) {
  if (!filters.classroomId) {
    setNotice('请先选择课堂', true)
    return
  }
  editingBatchId.value = batch?.id ?? null
  Object.assign(batchForm, { lessonNo: batch?.lessonNo || '', signDate: '', signType: 'code', durationMinutes: '10' })
  durationRowHidden.value = false
  batchEditorRef.value?.showModal()
}

function createBatch() {
  openBatchEditor()
}

function editSelectedBatch() {
  openBatchEditor(selectedBatch.value)
}

function closeBatchEditor() {
  batchEditorRef.value?.close()
}

function handleSignTypeChange(event) {
  durationRowHidden.value = event.target.value !== 'code'
}

async function saveBatch() {
  await runBusy('save-batch', async () => {
    const editingId = editingBatchId.value
    const payload = editingId != null ? { lessonNo: batchForm.lessonNo } : {
      classroomId: Number(filters.classroomId),
      lessonNo: batchForm.lessonNo,
      signDate: batchForm.signDate || null,
      signType: batchForm.signType,
      durationMinutes: Number(batchForm.durationMinutes)
    }
    let result
    try {
      result = editingId != null
        ? await put('/api/attendance/batch/' + editingId, payload)
        : await post('/api/attendance/batch', payload)
    } catch (error) {
      return
    }
    batchEditorRef.value?.close()
    setNotice(result.msg)
    await loadBatches(editingId ?? result.data.id)
  })
}

async function closeSelectedBatch() {
  const current = selectedBatch.value
  if (!current || !confirm('结束后学生无法使用该批次签到。确认结束？')) return
  await runBusy('close-batch', async () => {
    let result
    try {
      result = await put('/api/attendance/batch/' + current.id, { close: true })
    } catch (error) {
      return
    }
    setNotice(result.msg)
    await loadBatches(current.id)
  })
}

async function deleteSelectedBatch() {
  const current = selectedBatch.value
  if (!current || !confirm('空批次将删除，有考勤明细的批次将作废并保留记录。确认继续？')) return
  await runBusy('delete-batch', async () => {
    let result
    try {
      result = await del('/api/attendance/batch/' + current.id)
    } catch (error) {
      return
    }
    setNotice(result.msg)
    await loadBatches(result.data && result.data.voided ? current.id : '')
  })
}

function openMark(record, selectedId) {
  editingRecord.value = record?.id ?? null
  markBatchId.value = record?.batchId ?? selectedId
  markStudent.value = record?.studentName || ''
  markStatus.value = record?.status || 'present'
  markEditorRef.value?.showModal()
}

function closeMarkEditor() {
  markEditorRef.value?.close()
}

async function handleMarkNew() {
  const current = selectedBatch.value
  if (!current) return
  await runBusy('mark-new', async () => {
    const members = await allRows('/api/member/list', { classroomId: current.classroomId })
    if (!members) return
    if (selectedBatch.value?.id !== current.id) return
    if (!members.length) {
      setNotice('课堂暂无成员，请先维护班级名单。', true)
      return
    }
    markMembers.value = members
    markMemberId.value = String(members[0].id)
    openMark(null, current.id)
  })
}

async function saveMark() {
  const recordId = editingRecord.value
  await runBusy('save-mark', async () => {
    let result
    try {
      result = await put('/api/attendance/record', {
        batchId: markBatchId.value,
        recordId,
        memberId: recordId ? null : Number(markMemberId.value),
        status: markStatus.value
      })
    } catch (error) {
      return
    }
    markEditorRef.value?.close()
    setNotice(result.msg)
    await reload(currentPage.value)
  })
}

function summarize(rows) {
  const groups = new Map()
  for (const row of rows) {
    if (row.batchStatus === 2) continue
    for (const [dimension, id, name] of [
      ['按批次', row.batchId, row.signDate + ' ' + row.lessonNo],
      ['按学生', row.studentId || 'member-' + row.memberId, (row.studentNo || '—') + ' ' + row.studentName]
    ]) {
      const key = dimension + id
      if (!groups.has(key)) groups.set(key, { dimension, name, present: 0, late: 0, excused: 0, absent: 0 })
      groups.get(key)[row.status]++
    }
  }
  return [...groups.values()].map(group => {
    const total = group.present + group.late + group.excused + group.absent
    return [group.dimension, group.name, total, group.present, group.late, group.excused, group.absent,
      percentage(group.present + group.late, total)]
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
  const title = classroomName() + '考勤表'
  await runBusy(exportKeys[mode], async () => {
    const rows = await allRows('/api/attendance/records', { ...filters })
    if (!rows) return
    if (mode === 'print') {
      await printDocument(title, htmlTable(headings, rows.map(cells)))
      return
    }
    if (mode === 'details') {
      csv('考勤明细.csv', headings, rows.map(cells))
      return
    }
    csv('考勤汇总.csv', ['维度', '分组', '总人次', '出勤', '迟到', '请假', '缺勤', '出勤率'], summarize(rows))
  })
}

onMounted(async () => {
  const ready = await loadClassrooms()
  if (ready) await loadBatches()
})

onUnmounted(() => {
  wallVersion++
  clearInterval(wallTimer)
  wallTimer = 0
})
</script>

<template>
  <main class="container">
    <div class="m1-workspace">
      <h1 class="page-title">课堂考勤</h1>
      <form id="attendanceFilters" class="card" @submit.prevent="handleSearch">
        <div class="grid">
          <div class="form-row"><label for="attendanceClassroom">课堂</label><select class="input" id="attendanceClassroom" name="classroomId" required v-model="filters.classroomId" @change="handleClassroomChange"><option value="">{{ emptyClassroomText }}</option><option v-for="item in classrooms" :key="item.id" :value="String(item.id)">{{ item.name }}</option></select></div>
          <div class="form-row"><label for="attendanceBatch">考勤批次</label><select class="input" id="attendanceBatch" name="batchId" v-model="filters.batchId" @change="handleBatchChange"><option value="">全部批次</option><option v-for="batch in batches" :key="batch.id" :value="String(batch.id)">{{ batchOptionLabel(batch) }}</option></select></div>
          <div class="form-row"><label for="fromDate">起始日期</label><input class="input" type="date" id="fromDate" name="from" v-model="filters.from"></div>
          <div class="form-row"><label for="toDate">结束日期</label><input class="input" type="date" id="toDate" name="to" v-model="filters.to"></div>
          <div class="form-row"><label for="attendanceStudent">学号或姓名</label><input class="input" id="attendanceStudent" name="student" maxlength="50" v-model="filters.student"></div>
          <div class="form-row"><label for="attendanceStatus">状态</label><select class="input" id="attendanceStatus" name="status" v-model="filters.status">
            <option value="">全部</option><option value="present">出勤</option><option value="late">迟到</option>
            <option value="excused">请假</option><option value="absent">缺勤</option>
          </select></div>
          <div class="form-row"><label for="attendanceSort">排序</label><select class="input" id="attendanceSort" name="sortBy" v-model="filters.sortBy">
            <option value="date">签到日期倒序</option><option value="studentNo">学号</option>
            <option value="signTime">签到时间倒序</option><option value="status">状态</option>
          </select></div>
        </div>
        <div class="m1-actions"><button class="btn btn-primary" type="submit">查询</button></div>
      </form>
      <section class="card" aria-label="考勤操作">
        <div class="m1-actions">
          <button id="createBatch" class="btn btn-primary" @click="createBatch">新建批次</button>
          <button id="editBatch" class="btn" :disabled="editBatchDisabled" @click="editSelectedBatch">编辑节次</button>
          <button id="closeBatch" class="btn" :disabled="closeBatchDisabled || busyKeys.has('close-batch')" @click="closeSelectedBatch">结束批次</button>
          <button id="deleteBatch" class="btn" :disabled="deleteBatchDisabled || busyKeys.has('delete-batch')" @click="deleteSelectedBatch">删除或作废</button>
          <button id="markNew" class="btn" :disabled="markNewDisabled || busyKeys.has('mark-new')" @click="handleMarkNew">登记成员</button>
          <button id="exportAttendance" class="btn" :disabled="busyKeys.has(exportKeys.details)" @click="handleExport('details')">导出明细</button>
          <button id="exportSummary" class="btn" :disabled="busyKeys.has(exportKeys.summary)" @click="handleExport('summary')">导出汇总</button>
          <button id="printAttendance" class="btn" :disabled="busyKeys.has(exportKeys.print)" @click="handleExport('print')">打印考勤表</button>
        </div>
        <p id="attendanceNotice" class="notice" :class="{ 'notice-error': noticeError }" role="status" :hidden="!notice">{{ notice }}</p>
        <dl id="attendanceMetrics" class="m1-metrics">
          <div v-for="metric in metrics" :key="metric.label">
            <dt>{{ metric.label }}</dt>
            <dd>{{ metric.value }}<progress v-if="metric.count != null" :aria-label="metric.label" :title="metric.count + ' / ' + stats.total" :max="Math.max(stats.total, 1)" :value="metric.count"></progress></dd>
          </div>
        </dl>
        <details id="absentDetails" :hidden="absentDetailsHidden"><summary>缺勤名单</summary><ul id="absentList"><li v-for="(row, index) in absentRows" :key="index">{{ absentText(row) }}</li></ul></details>
      </section>
      <section class="card">
        <h2>考勤明细</h2>
        <div class="m1-table-wrap">
          <table class="table">
            <thead><tr><th>日期</th><th>节次</th><th>学号</th><th>姓名</th><th>状态</th><th>签到时间</th><th>来源</th><th>操作</th></tr></thead>
            <tbody id="attendanceRows">
              <template v-if="pageRows.length">
                <tr v-for="row in pageRows" :key="row.id">
                  <td v-for="(value, index) in cells(row)" :key="index">{{ value || '—' }}</td>
                  <td><button v-if="row.batchStatus !== 2" class="btn" :data-record-id="row.id" @click="openMark(row)">补签 / 改状态</button><template v-else>—</template></td>
                </tr>
              </template>
              <tr v-else><td colspan="8" class="m1-empty">{{ loaded ? '暂无数据' : '请选择课堂' }}</td></tr>
            </tbody>
          </table>
        </div>
        <div class="m1-actions"><button id="previousPage" class="btn" :disabled="previousDisabled" @click="previousPage">上一页</button><span id="pageInfo">{{ pageInfo }}</span><button id="nextPage" class="btn" :disabled="nextDisabled" @click="nextPage">下一页</button></div>
      </section>
      <section class="card" aria-labelledby="wallTitle">
        <h2 id="wallTitle">签到墙</h2>
        <p id="wallStatus" class="notice" role="status">{{ wallStatus }}</p>
        <div id="wallPeople" class="m1-wall">
          <div v-for="(person, index) in wallPeople" :key="person.id ?? index"><span class="m1-avatar" aria-hidden="true">{{ avatarChar(person) }}</span><strong>{{ person.name }}</strong><br><span class="muted">{{ statuses[person.status] }} {{ person.signTime || '' }}</span></div>
        </div>
      </section>
    </div>
    <section class="m1-print" id="m1Print" v-html="printHtml"></section>
  </main>
  <dialog id="batchEditor" class="m1-dialog" ref="batchEditorRef">
    <h2 id="batchEditorTitle">{{ batchEditorTitle }}</h2>
    <form id="batchForm" @submit.prevent="saveBatch">
      <div class="form-row"><label for="lessonNo">节次</label><input class="input" id="lessonNo" name="lessonNo" maxlength="50" required v-model="batchForm.lessonNo"></div>
      <div id="batchOptions" :hidden="editingBatchId != null">
        <div class="form-row"><label for="signDate">日期（默认今天）</label><input class="input" id="signDate" name="signDate" type="date" v-model="batchForm.signDate"></div>
        <div class="form-row"><label for="signType">签到方式</label><select class="input" id="signType" name="signType" v-model="batchForm.signType" @change="handleSignTypeChange"><option value="code">课堂口令（限时）</option><option value="manual">教师登记</option></select></div>
        <div class="form-row" id="durationRow" :hidden="durationRowHidden"><label for="durationMinutes">口令有效分钟数</label><input class="input" id="durationMinutes" name="durationMinutes" type="number" value="10" min="1" max="120" v-model="batchForm.durationMinutes"></div>
      </div>
      <div class="m1-actions"><button class="btn btn-primary" type="submit" :disabled="busyKeys.has('save-batch')">保存批次</button><button class="btn" id="cancelBatch" type="button" @click="closeBatchEditor">取消</button></div>
    </form>
  </dialog>
  <dialog id="markEditor" class="m1-dialog" ref="markEditorRef">
    <h2>登记考勤</h2>
    <p id="markStudent">{{ markStudent }}</p>
    <form id="markForm" @submit.prevent="saveMark">
      <div class="form-row" id="markMemberRow" :hidden="editingRecord != null"><label for="markMember">课堂成员</label><select class="input" id="markMember" v-model="markMemberId"><option v-for="member in markMembers" :key="member.id" :value="String(member.id)">{{ (member.studentNo || '—') + ' · ' + member.studentName }}</option></select></div>
      <div class="form-row"><label for="markStatus">考勤状态</label><select class="input" id="markStatus" v-model="markStatus">
        <option value="present">出勤</option><option value="late">迟到</option><option value="excused">请假</option><option value="absent">缺勤</option>
      </select></div>
      <div class="m1-actions"><button class="btn btn-primary" type="submit" :disabled="busyKeys.has('save-mark')">保存考勤</button><button class="btn" id="cancelMark" type="button" @click="closeMarkEditor">取消</button></div>
    </form>
  </dialog>
</template>
