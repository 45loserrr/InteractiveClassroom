<script setup>
import { computed, nextTick, onMounted, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { del, download, get, post, put } from '@/api/http'
import { getLoginUser } from '@/utils/auth'

const router = useRouter()
const user = getLoginUser()
const pageSize = 10

const form = reactive({
  name: '',
  term: '',
  startDate: '',
  endDate: '',
  joinMode: 'code'
})
const creating = ref(false)
const lastCreated = ref(null)

const editVisible = ref(false)
const editForm = reactive({
  id: '',
  name: '',
  term: '',
  startDate: '',
  endDate: '',
  joinMode: 'code'
})
const editTip = ref('')
const editCardEl = ref(null)

const classroomRows = ref([])
const page = ref(1)
const listLoading = ref(true)
const listError = ref('')
const listLoaded = ref(false)
const filter = reactive({
  keyword: '',
  status: '',
  term: '',
  sortBy: 'id',
  sortOrder: 'desc'
})

const overlayVisible = ref(false)
const modalTitle = ref('点名册')
const roster = ref(null)
const rosterRow = ref(null)
const rosterPrintVisible = ref(false)
const rosterId = ref(null)
const printArea = ref(null)

const statsVisible = ref(false)
const statsTitle = ref('')
const statsCells = ref([])
const statsBars = ref([])
const statsCardEl = ref(null)

const totalPages = computed(() => Math.max(1, Math.ceil(classroomRows.value.length / pageSize)))
const pagedRows = computed(() => {
  const start = (page.value - 1) * pageSize
  return classroomRows.value.slice(start, start + pageSize)
})
const listCountText = computed(() => (listLoaded.value ? '共 ' + classroomRows.value.length + ' 节' : ''))

function escapeHtml(value) {
  return String(value == null ? '' : value)
    .replace(/&/g, '&amp;')
    .replace(/</g, '&lt;')
    .replace(/>/g, '&gt;')
    .replace(/"/g, '&quot;')
    .replace(/'/g, '&#39;')
}

function today() {
  const d = new Date()
  const m = (d.getMonth() + 1 < 10 ? '0' : '') + (d.getMonth() + 1)
  const day = (d.getDate() < 10 ? '0' : '') + d.getDate()
  return d.getFullYear() + '-' + m + '-' + day
}

function findRow(id) {
  for (let i = 0; i < classroomRows.value.length; i++) {
    if (classroomRows.value[i].id === id) {
      return classroomRows.value[i]
    }
  }
  return null
}

function joinTimeText(value, fallback) {
  return value == null ? fallback : String(value).replace('T', ' ')
}

function buildQuery() {
  const params = []
  const keyword = filter.keyword.trim()
  const status = filter.status
  const term = filter.term.trim()
  if (keyword) {
    params.push('keyword=' + encodeURIComponent(keyword))
  }
  if (status !== '') {
    params.push('status=' + encodeURIComponent(status))
  }
  if (term) {
    params.push('term=' + encodeURIComponent(term))
  }
  params.push('sortBy=' + encodeURIComponent(filter.sortBy))
  params.push('order=' + encodeURIComponent(filter.sortOrder))
  return params.join('&')
}

async function loadList() {
  listLoading.value = true
  listError.value = ''
  try {
    const res = await get('/api/classroom/list?' + buildQuery())
    classroomRows.value = res.data || []
    page.value = 1
    listLoaded.value = true
  } catch (error) {
    listError.value = (error && error.message) || '请求失败'
  } finally {
    listLoading.value = false
  }
}

function changePage(delta) {
  page.value = Math.min(totalPages.value, Math.max(1, page.value + delta))
}

function resetFilter() {
  filter.keyword = ''
  filter.status = ''
  filter.term = ''
  filter.sortBy = 'id'
  filter.sortOrder = 'desc'
  loadList()
}

function onSortChange(event) {
  filter.sortBy = event.target.value
  loadList()
}

function onSortOrderChange(event) {
  filter.sortOrder = event.target.value
  loadList()
}

async function createClassroom() {
  const name = form.name.trim()
  if (!name) {
    alert('课程名称不能为空')
    return
  }
  const startDate = form.startDate
  const endDate = form.endDate
  if (startDate && endDate && endDate < startDate) {
    alert('结课日期不能早于开课日期')
    return
  }
  creating.value = true
  let res = null
  try {
    res = await post('/api/classroom', {
      name: name,
      term: form.term.trim(),
      startDate: startDate,
      endDate: endDate,
      joinMode: form.joinMode
    })
  } catch (error) {
    creating.value = false
    return
  }
  creating.value = false
  lastCreated.value = res.data
  form.name = ''
  form.term = ''
  form.startDate = ''
  form.endDate = ''
  loadList()
}

function copyCode() {
  const text = lastCreated.value ? lastCreated.value.code : ''
  if (!text || text === '------') {
    return
  }
  if (navigator.clipboard && navigator.clipboard.writeText) {
    navigator.clipboard.writeText(text).then(function () {
      alert('口令 ' + text + ' 已复制')
    }, function () {
      alert('复制失败，请手动选中口令复制：' + text)
    })
    return
  }
  const input = document.createElement('input')
  input.value = text
  document.body.appendChild(input)
  input.select()
  try {
    document.execCommand('copy')
    alert('口令 ' + text + ' 已复制')
  } catch (error) {
    alert('复制失败，请手动复制：' + text)
  }
  document.body.removeChild(input)
}

function gotoPublish() {
  if (lastCreated.value) {
    localStorage.setItem('classroomId', lastCreated.value.id)
    localStorage.setItem('classroomCode', lastCreated.value.code)
    localStorage.setItem('classroomName', lastCreated.value.name)
  }
  router.push({
    path: '/teacher/publish',
    query: lastCreated.value ? { classroomId: String(lastCreated.value.id) } : {}
  })
}

function enterClassroom(id) {
  const row = findRow(id)
  if (!row) {
    return
  }
  localStorage.setItem('classroomId', row.id)
  localStorage.setItem('classroomCode', row.code)
  localStorage.setItem('classroomName', row.name)
  alert('已切换到课堂「' + row.name + '」，发题、大屏、报告都会用这节课')
}

async function startEdit(id) {
  const row = findRow(id)
  if (!row) {
    return
  }
  editForm.id = row.id
  editForm.name = row.name || ''
  editForm.term = row.term || ''
  editForm.startDate = row.startDate || ''
  editForm.endDate = row.endDate || ''
  editForm.joinMode = row.joinMode || 'code'
  editTip.value = '正在修改：' + row.name
  editVisible.value = true
  await nextTick()
  if (editCardEl.value) {
    editCardEl.value.scrollIntoView({ behavior: 'smooth', block: 'center' })
  }
}

async function saveEdit() {
  const id = editForm.id
  const name = editForm.name.trim()
  if (!name) {
    alert('课程名称不能为空')
    return
  }
  const startDate = editForm.startDate
  const endDate = editForm.endDate
  if (startDate && endDate && endDate < startDate) {
    alert('结课日期不能早于开课日期')
    return
  }
  try {
    await put('/api/classroom/' + id, {
      name: name,
      term: editForm.term.trim(),
      startDate: startDate,
      endDate: endDate,
      joinMode: editForm.joinMode
    })
    cancelEdit()
    await loadList()
  } catch (error) {
  }
}

function cancelEdit() {
  editVisible.value = false
}

async function closeClassroom(id) {
  const row = findRow(id)
  if (!row) {
    return
  }
  if (!confirm('确认给「' + row.name + '」结课？结课后学生不能签到答题，数据全部保留。')) {
    return
  }
  try {
    await post('/api/classroom/' + id + '/close', {})
    await loadList()
  } catch (error) {
  }
}

async function reopenClassroom(id) {
  const row = findRow(id)
  if (!row) {
    return
  }
  if (!confirm('重新开课「' + row.name + '」？')) {
    return
  }
  try {
    await post('/api/classroom/' + id + '/reopen', {})
    await loadList()
  } catch (error) {
  }
}

async function deleteClassroom(id) {
  const row = findRow(id)
  if (!row) {
    return
  }
  if (!confirm('删除课堂「' + row.name + '」？只有没有成员、没有题目的课堂才能删。')) {
    return
  }
  try {
    await del('/api/classroom/' + id)
    await loadList()
  } catch (error) {
  }
}

async function showRoster(id) {
  const row = findRow(id)
  try {
    const res = await get('/api/classroom/' + id + '/roster')
    roster.value = res.data
    rosterRow.value = row
    modalTitle.value = '点名册 - ' + (row ? row.name : '')
    rosterPrintVisible.value = true
    rosterId.value = id
    overlayVisible.value = true
  } catch (error) {
  }
}

function closeModal() {
  overlayVisible.value = false
  rosterPrintVisible.value = false
}

async function printRoster() {
  const id = rosterId.value
  const row = findRow(Number(id))
  try {
    const res = await get('/api/classroom/' + id + '/roster')
    const data = res.data
    const head = '<h2>点名册 · ' + escapeHtml(data.classroomName) + '</h2>'
      + '<p>学期：' + escapeHtml(row && row.term ? row.term : '—')
      + '　口令：' + escapeHtml(row ? row.code : '')
      + '　共 ' + data.total + ' 人　打印日期：' + today() + '</p>'
    let body = '<table><thead><tr><th>序号</th><th>学号</th><th>姓名</th><th>加入时间</th><th>签到次数</th><th>签名</th></tr></thead><tbody>'
    const rows = data.rows || []
    for (let i = 0; i < rows.length; i++) {
      body += '<tr><td>' + (i + 1) + '</td><td>' + escapeHtml(rows[i].studentNo || '')
        + '</td><td>' + escapeHtml(rows[i].realName || '')
        + '</td><td>' + escapeHtml(joinTimeText(rows[i].joinTime, ''))
        + '</td><td>' + (rows[i].checkinCount == null ? 0 : rows[i].checkinCount)
        + '</td><td></td></tr>'
    }
    body += '</tbody></table>'
    printHtml(head + body)
  } catch (error) {
  }
}

function printCard(row) {
  if (!row) {
    return
  }
  const html = '<h2>课堂信息卡</h2>'
    + '<table><tbody>'
    + '<tr><th>课程名称</th><td>' + escapeHtml(row.name) + '</td></tr>'
    + '<tr><th>课堂口令</th><td style="font-size:26px;letter-spacing:6px;">' + escapeHtml(row.code) + '</td></tr>'
    + '<tr><th>学期</th><td>' + escapeHtml(row.term || '—') + '</td></tr>'
    + '<tr><th>起止日期</th><td>' + escapeHtml((row.startDate || '—') + ' ~ ' + (row.endDate || '—')) + '</td></tr>'
    + '<tr><th>入课方式</th><td>' + (row.joinMode === 'free' ? '自由加入' : '口令入课') + '</td></tr>'
    + '<tr><th>任课老师</th><td>' + escapeHtml(row.teacherName || user.realName || '') + '</td></tr>'
    + '</tbody></table>'
    + '<p>学生端地址：/student/join.html　打印日期：' + today() + '</p>'
  printHtml(html)
}

function printCardById(id) {
  const row = findRow(id)
  if (row) {
    printCard(row)
  }
}

function printAllLedger() {
  if (classroomRows.value.length === 0) {
    alert('还没有课堂可以打印')
    return
  }
  let html = '<h2>课堂清单</h2><p>共 ' + classroomRows.value.length + ' 节　打印日期：' + today() + '</p>'
    + '<table><thead><tr><th>编号</th><th>课程</th><th>口令</th><th>学期</th><th>起止</th><th>状态</th><th>成员</th><th>题目</th></tr></thead><tbody>'
  for (let i = 0; i < classroomRows.value.length; i++) {
    const r = classroomRows.value[i]
    html += '<tr><td>' + r.id + '</td><td>' + escapeHtml(r.name) + '</td><td>' + escapeHtml(r.code)
      + '</td><td>' + escapeHtml(r.term || '') + '</td><td>' + escapeHtml((r.startDate || '') + '~' + (r.endDate || ''))
      + '</td><td>' + (r.status === 0 ? '已结课' : '进行中') + '</td><td>' + (r.memberCount || 0)
      + '</td><td>' + (r.exerciseCount || 0) + '</td></tr>'
  }
  html += '</tbody></table>'
  printHtml(html)
}

function printHtml(html) {
  if (printArea.value) {
    printArea.value.innerHTML = html
  }
  window.print()
}

function statCell(label, value) {
  return { label: label, value: value == null ? 0 : value }
}

function barLine(label, value, max, tip) {
  const percent = Math.max(0, Math.min(100, max === 0 ? 0 : (value || 0) * 100 / max))
  return {
    label: label,
    value: value == null ? 0 : value,
    percent: percent,
    tip: tip,
    suffix: max === 100 ? '%' : ''
  }
}

function showStatsPanel(title, cells, bars) {
  statsTitle.value = title
  statsCells.value = cells
  statsBars.value = bars
  statsVisible.value = true
  nextTick(function () {
    if (statsCardEl.value) {
      statsCardEl.value.scrollIntoView({ behavior: 'smooth', block: 'start' })
    }
  })
}

function renderStats(data, name) {
  const cells = [
    statCell('成员数', data.memberCount),
    statCell('题目数', data.exerciseCount),
    statCell('互动场次', data.interactCount),
    statCell('签到人次', data.checkinCount),
    statCell('答题条数', data.answerCount),
    statCell('平均分', data.avgScore),
    statCell('正确率', data.accuracy + '%'),
    statCell('签到率', data.checkinRate + '%'),
    statCell('作业数', data.homeworkCount),
    statCell('作业提交', data.homeworkSubmitCount)
  ]
  const bars = [
    barLine('平均分', data.avgScore, 100, '满分 100 折算'),
    barLine('正确率', data.accuracy, 100, '答对条数 / 答题条数'),
    barLine('签到率', data.checkinRate, 100, '签到人次 / 成员数，封顶 100%')
  ]
  showStatsPanel(name, cells, bars)
}

async function showStats(id) {
  const row = findRow(id)
  try {
    const res = await get('/api/classroom/' + id + '/stats')
    renderStats(res.data, row ? row.name : '')
  } catch (error) {
  }
}

async function showLectureStats() {
  const results = await Promise.all(classroomRows.value.map(function (row) {
    return get('/api/classroom/' + row.id + '/stats').catch(function () {
      return null
    })
  }))
  const ok = []
  for (let i = 0; i < results.length; i++) {
    if (results[i] && results[i].code === 200) {
      ok.push(results[i].data)
    }
  }
  if (ok.length === 0) {
    alert('还没有课堂数据')
    return
  }
  const sum = { member: 0, exercise: 0, interact: 0, answers: 0, homework: 0 }
  for (let j = 0; j < ok.length; j++) {
    sum.member += ok[j].memberCount || 0
    sum.exercise += ok[j].exerciseCount || 0
    sum.interact += ok[j].interactCount || 0
    sum.answers += ok[j].answerCount || 0
    sum.homework += ok[j].homeworkCount || 0
  }
  const cells = [
    statCell('课堂数', ok.length),
    statCell('学生人次', sum.member),
    statCell('题目总数', sum.exercise),
    statCell('互动场次', sum.interact),
    statCell('答题条数', sum.answers),
    statCell('作业份数', sum.homework)
  ]
  const bars = []
  for (let k = 0; k < ok.length; k++) {
    bars.push(barLine(ok[k].name, ok[k].avgScore == null ? 0 : ok[k].avgScore, 100, '均分（满分 100 折算）'))
  }
  showStatsPanel('全部课堂（' + ok.length + ' 节）', cells, bars)
}

async function exportLedger() {
  try {
    await download('/api/classroom/export?' + buildQuery(), '课堂台账-' + today() + '.csv')
  } catch (error) {
  }
}

onMounted(loadList)
</script>

<template>
  <div class="container">
    <h1 class="page-title">课堂开设与课堂列表</h1>

    <div class="card">
      <h2>新建课堂</h2>
      <div class="two-col">
        <div class="form-row">
          <label for="name">课程名称</label>
          <input class="input" id="name" type="text" maxlength="100" placeholder="例如：软件工程" v-model="form.name">
        </div>
        <div class="form-row">
          <label for="term">学期</label>
          <input class="input" id="term" type="text" maxlength="50" placeholder="例如：2026秋" v-model="form.term">
        </div>
        <div class="form-row">
          <label for="startDate">开课日期</label>
          <input class="input" id="startDate" type="date" v-model="form.startDate">
        </div>
        <div class="form-row">
          <label for="endDate">预计结课日期</label>
          <input class="input" id="endDate" type="date" v-model="form.endDate">
        </div>
      </div>
      <div class="form-row">
        <label>入课方式</label>
        <div class="radio-line">
          <label><input type="radio" name="joinMode" value="code" v-model="form.joinMode"> 口令入课（默认）</label>
          <label><input type="radio" name="joinMode" value="free" v-model="form.joinMode"> 自由加入</label>
        </div>
      </div>
      <div class="btn-row" style="margin-top: 4px;">
        <button class="btn btn-primary" id="createBtn" :disabled="creating" @click="createClassroom">生成课堂口令</button>
      </div>
    </div>

    <div class="card" id="resultCard" v-if="lastCreated">
      <h2>课堂创建成功</h2>
      <p class="muted" id="resultName">{{ lastCreated.name }}（{{ lastCreated.term || '未填学期' }}）</p>
      <div class="code-box">
        <div class="code-text" id="codeText">{{ lastCreated.code }}</div>
      </div>
      <div class="btn-row">
        <button class="btn" @click="copyCode">复制口令</button>
        <button class="btn" @click="printCard(lastCreated)">打印信息卡</button>
        <button class="btn" @click="gotoPublish">去发题</button>
      </div>
    </div>

    <div class="card" id="editCard" v-if="editVisible" ref="editCardEl">
      <h2>修改课堂信息</h2>
      <input type="hidden" id="editId" :value="editForm.id">
      <div class="two-col">
        <div class="form-row">
          <label for="editName">课程名称</label>
          <input class="input" id="editName" type="text" maxlength="100" v-model="editForm.name">
        </div>
        <div class="form-row">
          <label for="editTerm">学期</label>
          <input class="input" id="editTerm" type="text" maxlength="50" v-model="editForm.term">
        </div>
        <div class="form-row">
          <label for="editStart">开课日期</label>
          <input class="input" id="editStart" type="date" v-model="editForm.startDate">
        </div>
        <div class="form-row">
          <label for="editEnd">结课日期</label>
          <input class="input" id="editEnd" type="date" v-model="editForm.endDate">
        </div>
      </div>
      <div class="form-row">
        <label>入课方式</label>
        <div class="radio-line">
          <label><input type="radio" name="editJoinMode" value="code" v-model="editForm.joinMode"> 口令入课</label>
          <label><input type="radio" name="editJoinMode" value="free" v-model="editForm.joinMode"> 自由加入</label>
        </div>
      </div>
      <div class="btn-row">
        <button class="btn btn-primary" @click="saveEdit">保存修改</button>
        <button class="btn" @click="cancelEdit">取消</button>
        <span class="muted" id="editTip">{{ editTip }}</span>
      </div>
    </div>

    <div class="card">
      <h2>课堂列表 <span class="muted" id="listCount">{{ listCountText }}</span></h2>
      <div class="filter-row" style="margin-bottom: 14px;">
        <div class="form-row" style="flex: 1; min-width: 220px;">
          <label for="keyword">课程名称 / 课堂口令</label>
          <input class="input" id="keyword" type="text" placeholder="输入名称或口令，支持模糊查" v-model="filter.keyword" @keydown.enter="loadList">
        </div>
        <div class="form-row">
          <label for="statusFilter">状态</label>
          <select class="input" id="statusFilter" v-model="filter.status">
            <option value="">全部</option>
            <option value="1">进行中</option>
            <option value="0">已结课</option>
          </select>
        </div>
        <div class="form-row">
          <label for="termFilter">学期</label>
          <input class="input" id="termFilter" type="text" placeholder="例如 2026" v-model="filter.term">
        </div>
        <div class="form-row">
          <label for="sortBy">排序</label>
          <select class="input" id="sortBy" v-model="filter.sortBy" @change="onSortChange">
            <option value="id">按编号</option>
            <option value="name">按名称</option>
            <option value="startDate">按开课日期</option>
            <option value="endDate">按结课日期</option>
            <option value="memberCount">按成员数</option>
            <option value="status">按状态</option>
          </select>
        </div>
        <div class="form-row">
          <label for="sortOrder">方向</label>
          <select class="input" id="sortOrder" v-model="filter.sortOrder" @change="onSortOrderChange">
            <option value="desc">倒序</option>
            <option value="asc">正序</option>
          </select>
        </div>
        <div class="form-row">
          <label>&nbsp;</label>
          <button class="btn btn-primary" @click="loadList()">查询</button>
        </div>
      </div>

      <div class="btn-row" style="margin-bottom: 12px;">
        <button class="btn" @click="resetFilter">重置条件</button>
        <button class="btn" @click="exportLedger">导出课堂台账（CSV）</button>
        <button class="btn" @click="printAllLedger">打印课堂清单</button>
        <button class="btn" @click="showLectureStats">全部课堂统计</button>
      </div>

      <table class="table">
        <thead>
        <tr>
          <th>编号</th>
          <th>课程名称</th>
          <th>口令</th>
          <th>学期</th>
          <th>起止日期</th>
          <th>状态</th>
          <th>成员</th>
          <th>题目</th>
          <th>互动</th>
          <th>均分</th>
          <th style="min-width: 210px;">操作</th>
        </tr>
        </thead>
        <tbody id="listBody">
        <tr v-if="listLoading"><td colspan="11" class="muted">正在加载…</td></tr>
        <tr v-else-if="listError"><td colspan="11" class="muted">加载失败：{{ listError }}</td></tr>
        <tr v-else-if="classroomRows.length === 0"><td colspan="11" class="muted">还没有课堂，先在上面填课程名建一节</td></tr>
        <template v-else>
          <tr v-for="row in pagedRows" :key="row.id">
            <td>{{ row.id }}</td>
            <td>{{ row.name }}</td>
            <td class="code-cell">{{ row.code }}</td>
            <td>{{ row.term || '—' }}</td>
            <td>{{ (row.startDate || '—') + ' ~ ' + (row.endDate || '—') }}</td>
            <td><span class="badge" :class="{ gray: row.status === 0 }">{{ row.status === 0 ? '已结课' : '进行中' }}</span></td>
            <td>{{ row.memberCount == null ? 0 : row.memberCount }}</td>
            <td>{{ row.exerciseCount == null ? 0 : row.exerciseCount }}</td>
            <td>{{ (row.checkinCount || 0) + (row.answerCount || 0) }}</td>
            <td>{{ row.avgScore == null ? 0 : row.avgScore }}</td>
            <td>
              <button class="link-btn" @click="enterClassroom(row.id)">进入</button>
              <button class="link-btn" @click="startEdit(row.id)">改课</button>
              <button class="link-btn" @click="showRoster(row.id)">点名册</button>
              <button class="link-btn" @click="printCardById(row.id)">信息卡</button>
              <button class="link-btn" @click="showStats(row.id)">统计</button>
              <button v-if="row.status !== 0" class="link-btn" @click="closeClassroom(row.id)">结课</button>
              <button v-else class="link-btn" @click="reopenClassroom(row.id)">重开</button>
              <button class="link-btn danger" @click="deleteClassroom(row.id)">删除</button>
            </td>
          </tr>
        </template>
        </tbody>
      </table>

      <div class="pager">
        <button class="btn btn-sm" id="prevBtn" :disabled="page <= 1" @click="changePage(-1)">上一页</button>
        <span class="muted" id="pageInfo">{{ page }} / {{ totalPages }}</span>
        <button class="btn btn-sm" id="nextBtn" :disabled="page >= totalPages" @click="changePage(1)">下一页</button>
        <span class="muted">每页 10 条，前端分页</span>
      </div>
    </div>

    <div class="card" id="statsCard" v-show="statsVisible" ref="statsCardEl">
      <h2>课堂统计 <span class="muted" id="statsTitle">{{ statsTitle }}</span></h2>
      <div class="stat-grid" id="statsGrid">
        <div class="stat-cell" v-for="(cell, index) in statsCells" :key="index">
          <div class="num">{{ cell.value }}</div>
          <div class="lbl">{{ cell.label }}</div>
        </div>
      </div>
      <div style="margin-top: 14px;" id="statsBars">
        <div class="bar-line" v-for="(bar, index) in statsBars" :key="index">
          <div class="bar-label"><span>{{ bar.label }}</span><span>{{ bar.value }}{{ bar.suffix }}</span></div>
          <div class="bar-track" :title="bar.tip"><div class="bar-fill" :style="{ width: bar.percent + '%' }"></div></div>
        </div>
      </div>
    </div>
  </div>

  <div class="overlay" id="overlay" :class="{ show: overlayVisible }">
    <div class="modal">
      <h3 id="modalTitle">{{ modalTitle }}</h3>
      <div id="modalBody">
        <template v-if="roster">
          <p class="muted">课堂：{{ roster.classroomName }}　入课方式：{{ roster.joinMode === 'free' ? '自由加入' : '口令入课' }}　共 {{ roster.total }} 人</p>
          <p class="muted" v-if="!roster.rows || roster.rows.length === 0">还没有学生加入。把口令 {{ rosterRow ? rosterRow.code : '' }} 发给学生即可。</p>
          <table class="table" v-else>
            <thead><tr><th>序号</th><th>学号</th><th>姓名</th><th>账号</th><th>加入时间</th><th>签到次数</th></tr></thead>
            <tbody>
              <tr v-for="(r, index) in roster.rows" :key="index">
                <td>{{ index + 1 }}</td>
                <td>{{ r.studentNo || '—' }}</td>
                <td>{{ r.realName || '—' }}</td>
                <td>{{ r.username || '—' }}</td>
                <td>{{ joinTimeText(r.joinTime, '—') }}</td>
                <td>{{ r.checkinCount == null ? 0 : r.checkinCount }}</td>
              </tr>
            </tbody>
          </table>
        </template>
      </div>
      <div class="btn-row" style="margin-top: 14px;">
        <button class="btn btn-primary" @click="printRoster" id="rosterPrintBtn" v-show="rosterPrintVisible">打印点名册</button>
        <button class="btn" @click="closeModal">关闭</button>
      </div>
    </div>
  </div>

  <div id="printArea" ref="printArea"></div>
</template>

<style scoped>
.code-box {
  margin: 6px 0 14px;
  padding: 18px 12px;
  background: #f6f9ff;
  border: 1px dashed #b9cef0;
  border-radius: 6px;
  text-align: center;
}
.code-text {
  font-family: Consolas, "Courier New", monospace;
  font-size: 40px;
  font-weight: bold;
  letter-spacing: 8px;
  color: #1a4f9c;
  user-select: all;
}
.btn-row { display: flex; gap: 10px; flex-wrap: wrap; align-items: center; }
.code-cell {
  font-family: Consolas, "Courier New", monospace;
  font-size: 15px;
  letter-spacing: 2px;
  color: #1a4f9c;
}
.empty-tip { color: #888; font-size: 13px; margin: 10px 0 0; }
.btn-danger { background: #fff0f0; border-color: #e5b4b4; color: #a33; }
.btn-danger:hover { background: #ffe3e3; }
.btn-sm { padding: 4px 9px; font-size: 12px; }
.link-btn {
  background: none; border: none; padding: 0 6px 0 0;
  color: #1a73e8; cursor: pointer; font-size: 13px; font-family: inherit;
}
.link-btn.danger { color: #a33; }
.link-btn:disabled { color: #aaa; cursor: not-allowed; }
.filter-row { display: flex; gap: 10px; flex-wrap: wrap; align-items: flex-end; }
.filter-row .form-row { margin-bottom: 0; min-width: 150px; }
.two-col { display: grid; grid-template-columns: 1fr 1fr; gap: 12px; }
.state-on { color: #256d36; font-weight: bold; }
.state-off { color: #999; }
.badge {
  display: inline-block; padding: 1px 8px; border-radius: 10px;
  font-size: 12px; background: #eefaf1; color: #256d36;
}
.badge.gray { background: #f1f1f1; color: #777; }
.pager { display: flex; gap: 8px; align-items: center; margin-top: 12px; }
.overlay {
  position: fixed; inset: 0; background: rgba(0, 0, 0, 0.45);
  display: none; align-items: center; justify-content: center; z-index: 200;
}
.overlay.show { display: flex; }
.modal {
  background: #fff; border-radius: 8px; padding: 18px 22px;
  width: 640px; max-width: 92vw; max-height: 86vh; overflow: auto;
}
.modal h3 { margin: 0 0 12px; font-size: 17px; }
.bar-line { margin-bottom: 10px; }
.bar-line .bar-label { display: flex; justify-content: space-between; font-size: 13px; margin-bottom: 3px; }
.bar-track { height: 10px; background: #eee; border-radius: 5px; overflow: hidden; }
.bar-fill { height: 100%; background: #1a73e8; }
.stat-grid { display: grid; grid-template-columns: repeat(auto-fill, minmax(150px, 1fr)); gap: 10px; }
.stat-cell { background: #f6f9ff; border: 1px solid #dbe8fb; border-radius: 6px; padding: 10px 12px; }
.stat-cell .num { font-size: 22px; font-weight: bold; color: #1a4f9c; }
.stat-cell .lbl { font-size: 12px; color: #666; }
#printArea { display: none; }
@media print {
  :global(.navbar) { display: none !important; }
  .container, .overlay { display: none !important; }
  #printArea { display: block !important; padding: 10mm; }
  #printArea :deep(h2) { font-size: 20px; margin: 0 0 12px; }
  #printArea :deep(table) { width: 100%; border-collapse: collapse; font-size: 13px; }
  #printArea :deep(table th), #printArea :deep(table td) { border: 1px solid #666; padding: 6px 8px; }
}
</style>
