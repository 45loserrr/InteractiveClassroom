<script setup>
import { computed, nextTick, onMounted, ref } from 'vue'
import { useRoute } from 'vue-router'
import { del, download, get, post, put } from '@/api/http'

const route = useRoute()

const classrooms = ref([])
const currentClassroomId = ref(0)
const classroomTip = ref('正在加载课堂…')
const exercises = ref([])
const exerciseState = ref('initial')
const selectedExerciseId = ref(0)
const listRows = ref([])
const listLoading = ref(true)
const listError = ref('')
const listCountText = ref('')

const editingId = ref('')
const hwTitle = ref('')
const hwDeadline = ref('')
const hwScore = ref(10)
const hwAttach = ref('')
const formTip = ref('')
const saving = ref(false)

const kw = ref('')
const ftStatus = ref('')
const ftDeadline = ref('')
const ftSort = ref('id')
const ftOrder = ref('desc')

const statsData = ref(null)
const statsVisible = ref(false)
const statsCardRef = ref(null)

const modalVisible = ref(false)
const modalTitle = ref('作业详情')
const modalSub = ref('')
const currentDetail = ref(null)
const gradeDrafts = ref({})

const printData = ref({ name: '', count: 0, date: '', rows: [] })

const formTitle = computed(() => (editingId.value ? '修改作业（编号 ' + editingId.value + '）' : '发布作业'))
const saveBtnText = computed(() => (editingId.value ? '保存修改' : '发布作业'))
const detailHomework = computed(() => (currentDetail.value && currentDetail.value.homework) || {})
const statsScope = computed(() => (statsData.value && statsData.value.scope) || '')
const statsItems = computed(() => (statsData.value && statsData.value.items) || [])
const statsCells = computed(() => {
  const data = statsData.value || {}
  return [
    { label: '作业总数', value: statValue(data.homeworkTotal) },
    { label: '进行中', value: statValue(data.openCount) },
    { label: '已关闭', value: statValue(data.closedCount) },
    { label: '提交份数', value: statValue(data.submitTotal) },
    { label: '迟交份数', value: statValue(data.lateTotal) },
    { label: '提交率', value: (data.submitRate || 0) + '%' },
    { label: '按时率', value: (data.onTimeRate || 0) + '%' },
    { label: '平均分', value: statValue(data.avgScore) }
  ]
})

function statValue(value) {
  return value == null ? 0 : value
}

function cut(text, max) {
  const s = String(text || '')
  return s.length > max ? s.substring(0, max) + '…' : s
}

function findClassroom(id) {
  return classrooms.value.find((item) => item.id === id) || null
}

function getQueryId() {
  const fromRoute = Number(route.query.classroomId || 0)
  if (fromRoute) {
    return fromRoute
  }
  const search = new URLSearchParams(window.location.search)
  return Number(search.get('classroomId') || 0)
}

async function loadClassrooms() {
  let res
  try {
    res = await get('/api/classroom/list', { sortBy: 'id', order: 'desc' })
  } catch (error) {
    return
  }
  classrooms.value = res.data || []
  if (classrooms.value.length === 0) {
    currentClassroomId.value = 0
    classroomTip.value = '还没有课堂，请先到「建课」页面建一节。'
    return
  }
  const wanted = getQueryId() || Number(localStorage.getItem('classroomId') || 0)
  const exists = classrooms.value.some((item) => item.id === wanted)
  currentClassroomId.value = exists ? wanted : classrooms.value[0].id
  const current = findClassroom(currentClassroomId.value)
  classroomTip.value = '当前：' + (current ? current.name : '') + '　口令：' + (current ? current.code : '')
  localStorage.setItem('classroomId', String(currentClassroomId.value))
  loadExercises()
  loadList()
}

function switchClassroom(event) {
  currentClassroomId.value = Number(event.target.value)
  localStorage.setItem('classroomId', String(currentClassroomId.value))
  const current = findClassroom(currentClassroomId.value)
  classroomTip.value = '当前：' + (current ? current.name : '') + '　口令：' + (current ? current.code : '')
  cancelEdit()
  loadExercises()
  loadList()
}

async function loadExercises() {
  let res
  try {
    res = await get('/api/exercise/bank', {
      classroomId: currentClassroomId.value,
      sortBy: 'id',
      order: 'desc'
    })
  } catch (error) {
    exerciseState.value = 'error'
    selectedExerciseId.value = 0
    return
  }
  exercises.value = res.data || []
  if (exercises.value.length === 0) {
    exerciseState.value = 'empty'
    selectedExerciseId.value = 0
    return
  }
  exerciseState.value = 'ok'
  selectedExerciseId.value = exercises.value[0].id
  pickExercise()
}

function onExerciseChange(event) {
  selectedExerciseId.value = event.target.value
  pickExercise()
}

function pickExercise() {
  const id = Number(selectedExerciseId.value)
  const exercise = exercises.value.find((item) => item.id === id)
  if (exercise) {
    hwTitle.value = cut(exercise.title, 60)
  }
}

async function saveHomework() {
  const originalEditingId = editingId.value
  const payload = {
    classroomId: currentClassroomId.value,
    exerciseId: Number(selectedExerciseId.value),
    title: hwTitle.value.trim(),
    deadline: hwDeadline.value,
    fullScore: Number(hwScore.value || 10),
    attachNote: hwAttach.value.trim()
  }
  if (!payload.deadline) {
    window.alert('请填截止时间')
    return
  }
  let url = '/api/homework'
  if (originalEditingId) {
    url = '/api/homework/' + originalEditingId
    delete payload.classroomId
    delete payload.exerciseId
  }
  saving.value = true
  let res
  try {
    res = originalEditingId ? await put(url, payload) : await post(url, payload)
  } catch (error) {
    saving.value = false
    return
  }
  saving.value = false
  formTip.value = originalEditingId
    ? '修改成功' + (res.data && res.data.extended ? '（已延长截止，迟交同学可补交）' : '')
    : '作业已发布'
  if (!originalEditingId) {
    hwAttach.value = ''
    hwDeadline.value = ''
  }
  cancelEdit()
  loadList()
}

function toLocalInput(text) {
  if (!text) {
    return ''
  }
  return String(text).replace(' ', 'T').substring(0, 16)
}

function startEdit(id) {
  const row = listRows.value.find((item) => item.id === id)
  if (!row) {
    return
  }
  editingId.value = String(row.id)
  hwTitle.value = row.title || ''
  hwDeadline.value = toLocalInput(row.deadline)
  hwScore.value = row.fullScore || 10
  hwAttach.value = row.attachNote || ''
  formTip.value = '把截止时间往后改就是延长补交'
  window.scrollTo({ top: 0, behavior: 'smooth' })
}

function cancelEdit() {
  editingId.value = ''
  hwTitle.value = ''
  hwDeadline.value = ''
  hwScore.value = 10
  hwAttach.value = ''
}

function buildQuery() {
  const params = { classroomId: currentClassroomId.value }
  const keyword = kw.value.trim()
  if (keyword) {
    params.keyword = keyword
  }
  if (ftStatus.value) {
    params.status = ftStatus.value
  }
  if (ftDeadline.value) {
    params.deadlineState = ftDeadline.value
  }
  params.sortBy = ftSort.value
  params.order = ftOrder.value
  return params
}

async function loadList() {
  if (!currentClassroomId.value) {
    return
  }
  listLoading.value = true
  listError.value = ''
  let res
  try {
    res = await get('/api/homework/list', buildQuery())
  } catch (error) {
    listLoading.value = false
    listError.value = error.message || ''
    return
  }
  listRows.value = res.data || []
  listCountText.value = '共 ' + listRows.value.length + ' 份'
  listLoading.value = false
}

function onStatusChange(event) {
  ftStatus.value = event.target.value
  loadList()
}

function onDeadlineChange(event) {
  ftDeadline.value = event.target.value
  loadList()
}

function onSortChange(event) {
  ftSort.value = event.target.value
  loadList()
}

function onOrderChange(event) {
  ftOrder.value = event.target.value
  loadList()
}

function resetFilter() {
  kw.value = ''
  ftStatus.value = ''
  ftDeadline.value = ''
  ftSort.value = 'id'
  ftOrder.value = 'desc'
  loadList()
}

async function closeHomework(id) {
  if (!window.confirm('关闭这份作业？已提交的作业和成绩都会保留。')) {
    return
  }
  try {
    await post('/api/homework/' + id + '/close', {})
  } catch (error) {
    return
  }
  loadList()
}

async function reopenHomework(id) {
  if (!window.confirm('重新开放这份作业？')) {
    return
  }
  try {
    await post('/api/homework/' + id + '/reopen', {})
  } catch (error) {
    return
  }
  loadList()
}

async function deleteHomework(id) {
  if (!window.confirm('删除这份作业？只有一个人都没交的时候才能删。')) {
    return
  }
  try {
    await del('/api/homework/' + id)
  } catch (error) {
    return
  }
  loadList()
}

async function showDetail(id) {
  let res
  try {
    res = await get('/api/homework/' + id + '/detail')
  } catch (error) {
    return
  }
  const data = res.data || {}
  currentDetail.value = data
  const hw = data.homework || {}
  modalTitle.value = '作业详情 - ' + (hw.title || '')
  modalSub.value = '截止 ' + (hw.deadline || '') + '　满分 ' + (hw.fullScore || 10) + ' 分　成员 ' + data.memberCount
    + ' 人　已交 ' + data.submitCount + ' 人　题目答案：' + (data.exerciseAnswer || '')
    + (hw.attachNote ? '　附件要求：' + hw.attachNote : '')
  const drafts = {}
  const submits = data.submits || []
  for (const s of submits) {
    drafts[s.studentId] = {
      score: s.score == null ? '' : String(s.score),
      comment: s.comment || ''
    }
  }
  gradeDrafts.value = drafts
  modalVisible.value = true
}

function formatSubmitTime(value) {
  return String(value || '').replace('T', ' ')
}

async function grade(studentId) {
  const hw = detailHomework.value
  const draft = gradeDrafts.value[studentId] || { score: '', comment: '' }
  try {
    await post('/api/homework/' + hw.id + '/grade', {
      studentId: studentId,
      score: draft.score,
      comment: draft.comment
    })
  } catch (error) {
    return
  }
  modalTitle.value = '作业详情 - ' + (hw.title || '') + '（已保存批改）'
  loadList()
}

async function reject(studentId) {
  const hw = detailHomework.value
  const reason = window.prompt('打回重做，填个理由（可以留空）：', '请重做后再提交')
  if (reason === null) {
    return
  }
  try {
    await post('/api/homework/' + hw.id + '/reject', {
      studentId: studentId,
      comment: reason
    })
  } catch (error) {
    return
  }
  showDetail(hw.id)
}

function closeModal() {
  modalVisible.value = false
}

function exportData(type) {
  let url = '/api/homework/export?classroomId=' + currentClassroomId.value + '&type=' + type
  if (ftStatus.value) {
    url += '&status=' + ftStatus.value
  }
  download(url, type === 'score' ? '作业成绩单.csv' : '作业台账.csv').catch(() => {})
}

function today() {
  const d = new Date()
  const m = (d.getMonth() + 1 < 10 ? '0' : '') + (d.getMonth() + 1)
  const day = (d.getDate() < 10 ? '0' : '') + d.getDate()
  return d.getFullYear() + '-' + m + '-' + day
}

async function printList() {
  if (listRows.value.length === 0) {
    window.alert('还没有作业可以打印')
    return
  }
  const name = (findClassroom(currentClassroomId.value) || {}).name || ''
  printData.value = {
    name: name,
    count: listRows.value.length,
    date: today(),
    rows: listRows.value.map((row) => ({
      id: row.id,
      title: row.title,
      deadline: row.deadline,
      fullScore: row.fullScore,
      submitCount: row.submitCount,
      memberCount: row.memberCount,
      status: row.status
    }))
  }
  await nextTick()
  window.print()
}

async function showStats() {
  let res
  try {
    res = await get('/api/homework/stats', { classroomId: currentClassroomId.value })
  } catch (error) {
    return
  }
  statsData.value = res.data || {}
  statsVisible.value = true
  await nextTick()
  if (statsCardRef.value) {
    statsCardRef.value.scrollIntoView({ behavior: 'smooth', block: 'start' })
  }
}

onMounted(loadClassrooms)
</script>

<template>
  <div class="container">
    <h1 class="page-title">作业发布与批改</h1>

    <div class="card">
      <h2>当前课堂</h2>
      <div class="filter-row">
        <div class="form-row" style="flex:1; min-width:240px;">
          <label for="classroomSelect">课堂</label>
          <select class="input" id="classroomSelect" :value="currentClassroomId" @change="switchClassroom">
            <template v-if="classrooms.length === 0">
              <option value="0">还没有课堂，先去建课</option>
            </template>
            <template v-else>
              <option v-for="c in classrooms" :key="c.id" :value="c.id">{{ c.name }}（{{ c.term || '未填学期' }}{{ c.status === 0 ? '·已结课' : '' }}）</option>
            </template>
          </select>
        </div>
        <div class="form-row">
          <label>&nbsp;</label>
          <button class="btn" @click="loadClassrooms()">刷新课堂</button>
        </div>
      </div>
      <p class="muted" id="classroomTip">{{ classroomTip }}</p>
    </div>

    <div class="card">
      <h2 id="formTitle">{{ formTitle }}</h2>
      <input type="hidden" id="editingId" :value="editingId">

      <div class="form-row">
        <label for="exerciseSelect">作业题目（来自当前课堂题库）</label>
        <select class="input" id="exerciseSelect" :value="selectedExerciseId" @change="onExerciseChange">
          <template v-if="exerciseState === 'ok'">
            <option v-for="ex in exercises" :key="ex.id" :value="ex.id">#{{ ex.id }}　{{ cut(ex.title, 44) }}（答案 {{ ex.answer }}）</option>
          </template>
          <option v-else-if="exerciseState === 'error'" :value="0">题库加载失败</option>
          <option v-else-if="exerciseState === 'empty'" :value="0">这节课还没有题目，先去发题</option>
        </select>
      </div>

      <div class="two-col">
        <div class="form-row">
          <label for="hwTitle">作业标题</label>
          <input class="input" id="hwTitle" maxlength="200" placeholder="默认取题干前 60 字" v-model="hwTitle">
        </div>
        <div class="form-row">
          <label for="hwDeadline">截止时间</label>
          <input class="input" id="hwDeadline" type="datetime-local" v-model="hwDeadline">
        </div>
        <div class="form-row">
          <label for="hwScore">满分</label>
          <input class="input" id="hwScore" type="number" min="1" max="100" v-model="hwScore">
        </div>
        <div class="form-row">
          <label for="hwAttach">附件要求（只做说明，本轮不做文件上传）</label>
          <input class="input" id="hwAttach" maxlength="500" placeholder="例如：交实验报告 PDF，命名 学号-姓名" v-model="hwAttach">
        </div>
      </div>

      <div class="btn-row">
        <button class="btn btn-primary" id="saveBtn" :disabled="saving" @click="saveHomework()">{{ saveBtnText }}</button>
        <button class="btn" id="cancelBtn" :style="{ display: editingId ? 'inline-block' : 'none' }" @click="cancelEdit()">取消</button>
        <span class="muted" id="formTip">{{ formTip }}</span>
      </div>
    </div>

    <div class="card">
      <h2>作业列表 <span class="muted" id="listCount">{{ listCountText }}</span></h2>
      <div class="filter-row" style="margin-bottom: 12px;">
        <div class="form-row" style="flex:1; min-width:200px;">
          <label for="kw">作业标题</label>
          <input class="input" id="kw" placeholder="模糊匹配标题" v-model="kw" @keydown.enter="loadList">
        </div>
        <div class="form-row">
          <label for="ftStatus">状态</label>
          <select class="input" id="ftStatus" :value="ftStatus" @change="onStatusChange">
            <option value="">全部</option>
            <option value="1">进行中</option>
            <option value="2">已关闭</option>
          </select>
        </div>
        <div class="form-row">
          <label for="ftDeadline">截止</label>
          <select class="input" id="ftDeadline" :value="ftDeadline" @change="onDeadlineChange">
            <option value="">全部</option>
            <option value="open">未到期</option>
            <option value="overdue">已过期</option>
            <option value="soon">三天内到期</option>
          </select>
        </div>
        <div class="form-row">
          <label for="ftSort">排序</label>
          <select class="input" id="ftSort" :value="ftSort" @change="onSortChange">
            <option value="id">按编号</option>
            <option value="deadline">按截止时间</option>
            <option value="createTime">按发布时间</option>
            <option value="submitRate">按提交率</option>
            <option value="status">按状态</option>
          </select>
        </div>
        <div class="form-row">
          <label for="ftOrder">方向</label>
          <select class="input" id="ftOrder" :value="ftOrder" @change="onOrderChange">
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
        <button class="btn" @click="resetFilter()">重置</button>
        <button class="btn" @click="exportData('ledger')">导出作业台账</button>
        <button class="btn" @click="exportData('score')">导出成绩单</button>
        <button class="btn" @click="printList()">打印作业单</button>
        <button class="btn" @click="showStats()">作业统计</button>
      </div>

      <table class="table">
        <thead>
        <tr>
          <th>编号</th>
          <th>作业标题</th>
          <th>截止时间</th>
          <th>满分</th>
          <th>成员</th>
          <th>已交</th>
          <th>提交率</th>
          <th>按时率</th>
          <th>均分</th>
          <th>状态</th>
          <th style="min-width:190px;">操作</th>
        </tr>
        </thead>
        <tbody id="listBody">
        <tr v-if="listLoading"><td colspan="11" class="muted">正在加载…</td></tr>
        <tr v-else-if="listError"><td colspan="11" class="muted">加载失败：{{ listError }}</td></tr>
        <tr v-else-if="listRows.length === 0"><td colspan="11" class="muted">这节课还没有作业，在上面选一道题发布</td></tr>
        <template v-else>
          <tr v-for="row in listRows" :key="row.id">
            <td>{{ row.id }}</td>
            <td class="title-cell" :title="row.title || ''">{{ cut(row.title, 34) }}</td>
            <td>{{ row.deadline }}<template v-if="row.overdue"><br><span class="badge warn">已过期</span></template></td>
            <td>{{ row.fullScore }}</td>
            <td>{{ row.memberCount }}</td>
            <td>{{ row.submitCount }}</td>
            <td>{{ row.submitRate }}%</td>
            <td>{{ row.onTimeRate }}%</td>
            <td>{{ row.avgScore }}</td>
            <td><span class="badge" :class="{ gray: row.status === 2 }">{{ row.status === 2 ? '已关闭' : '进行中' }}</span></td>
            <td>
              <button class="link-btn" @click="showDetail(row.id)">详情/批改</button>
              <button class="link-btn" @click="startEdit(row.id)">延长期限</button>
              <button v-if="row.status !== 2" class="link-btn" @click="closeHomework(row.id)">关闭</button>
              <button v-else class="link-btn" @click="reopenHomework(row.id)">重开</button>
              <button class="link-btn danger" @click="deleteHomework(row.id)">删除</button>
            </td>
          </tr>
        </template>
        </tbody>
      </table>
    </div>

    <div class="card" id="statsCard" ref="statsCardRef" :style="{ display: statsVisible ? 'block' : 'none' }">
      <h2>作业统计 <span class="muted" id="statsScope">{{ statsScope }}</span></h2>
      <div class="stat-grid" id="statsGrid">
        <div class="stat-cell" v-for="cell in statsCells" :key="cell.label">
          <div class="num">{{ cell.value }}</div>
          <div class="lbl">{{ cell.label }}</div>
        </div>
      </div>
      <table class="table" style="margin-top:14px;">
        <thead><tr><th>编号</th><th>作业</th><th>成员</th><th>提交数</th><th>提交率</th><th>按时率</th><th>均分</th></tr></thead>
        <tbody id="statsBody">
        <template v-if="statsItems.length === 0">
          <tr><td colspan="7" class="muted">还没有作业</td></tr>
        </template>
        <template v-else>
          <tr v-for="item in statsItems" :key="item.id">
            <td>{{ item.id }}</td>
            <td>{{ cut(item.title, 36) }}</td>
            <td>{{ item.memberCount }}</td>
            <td>{{ item.submitCount }}</td>
            <td>{{ item.submitRate }}%</td>
            <td>{{ item.onTimeRate }}%</td>
            <td>{{ item.avgScore }}</td>
          </tr>
        </template>
        </tbody>
      </table>
    </div>
  </div>

  <div class="overlay" id="overlay" :class="{ show: modalVisible }">
    <div class="modal">
      <h3 id="modalTitle">{{ modalTitle }}</h3>
      <p class="muted" id="modalSub">{{ modalSub }}</p>
      <div id="modalBody">
        <template v-if="currentDetail">
          <p v-if="!currentDetail.submits || currentDetail.submits.length === 0" class="muted">还没有同学提交。把口令发给学生，让学生在作业页提交。</p>
          <table v-else class="table">
            <thead>
            <tr>
              <th>学生</th>
              <th>学号</th>
              <th>选项</th>
              <th>得分</th>
              <th>迟交</th>
              <th>状态</th>
              <th>提交时间</th>
              <th>评语</th>
              <th style="min-width:110px;">操作</th>
            </tr>
            </thead>
            <tbody>
            <tr v-for="s in currentDetail.submits" :key="s.studentId">
              <td>{{ s.realName || s.username || ('学生 ' + s.studentId) }}</td>
              <td>{{ s.studentNo || '—' }}</td>
              <td>{{ s.chooseOption || '' }}</td>
              <td><input class="score-input" :id="'score-' + s.studentId" type="number" min="0" :max="detailHomework.fullScore || 10" :value="gradeDrafts[s.studentId].score" @input="gradeDrafts[s.studentId].score = $event.target.value"></td>
              <td>{{ s.late === 1 ? '迟交' : '按时' }}</td>
              <td>{{ s.status === 2 ? '已打回' : (s.status === 1 ? '已批改' : '待批改') }}</td>
              <td>{{ formatSubmitTime(s.submitTime) }}</td>
              <td><input class="comment-input" :id="'cmt-' + s.studentId" type="text" maxlength="500" :value="gradeDrafts[s.studentId].comment" @input="gradeDrafts[s.studentId].comment = $event.target.value"></td>
              <td>
                <button class="link-btn" @click="grade(s.studentId)">保存批改</button>
                <button class="link-btn danger" @click="reject(s.studentId)">打回</button>
              </td>
            </tr>
            </tbody>
          </table>
        </template>
      </div>
      <div class="btn-row" style="margin-top:14px;">
        <button class="btn" @click="closeModal()">关闭</button>
      </div>
    </div>
  </div>

  <div id="printArea">
    <template v-if="printData.rows.length">
      <h2>作业单 · {{ printData.name }}</h2>
      <p>共 {{ printData.count }} 份　打印日期：{{ printData.date }}</p>
      <table>
        <thead>
        <tr><th>编号</th><th>作业标题</th><th>截止时间</th><th>满分</th><th>已交/成员</th><th>状态</th></tr>
        </thead>
        <tbody>
        <tr v-for="r in printData.rows" :key="r.id">
          <td>{{ r.id }}</td>
          <td>{{ r.title }}</td>
          <td>{{ r.deadline }}</td>
          <td>{{ r.fullScore }}</td>
          <td>{{ r.submitCount }}/{{ r.memberCount }}</td>
          <td>{{ r.status === 2 ? '已关闭' : '进行中' }}</td>
        </tr>
        </tbody>
      </table>
    </template>
  </div>
</template>

<style scoped>
.two-col { display: grid; grid-template-columns: 1fr 1fr; gap: 12px; }
.btn-row { display: flex; gap: 10px; flex-wrap: wrap; align-items: center; }
.btn-sm { padding: 4px 9px; font-size: 12px; }
.btn-danger { background: #fff0f0; border-color: #e5b4b4; color: #a33; }
.link-btn { background: none; border: none; padding: 0 6px 0 0; color: #1a73e8; cursor: pointer; font-size: 13px; font-family: inherit; }
.link-btn.danger { color: #a33; }
.filter-row { display: flex; gap: 10px; flex-wrap: wrap; align-items: flex-end; }
.filter-row .form-row { margin-bottom: 0; min-width: 130px; }
.badge { display: inline-block; padding: 1px 8px; border-radius: 10px; font-size: 12px; background: #eefaf1; color: #256d36; }
.badge.gray { background: #f1f1f1; color: #777; }
.badge.warn { background: #fff5e6; color: #a66300; }
.stat-grid { display: grid; grid-template-columns: repeat(auto-fill, minmax(140px, 1fr)); gap: 10px; }
.stat-cell { background: #f6f9ff; border: 1px solid #dbe8fb; border-radius: 6px; padding: 10px 12px; }
.stat-cell .num { font-size: 22px; font-weight: bold; color: #1a4f9c; }
.stat-cell .lbl { font-size: 12px; color: #666; }
.overlay { position: fixed; inset: 0; background: rgba(0,0,0,0.45); display: none; align-items: center; justify-content: center; z-index: 200; }
.overlay.show { display: flex; }
.modal { background: #fff; border-radius: 8px; padding: 18px 22px; width: 900px; max-width: 94vw; max-height: 86vh; overflow: auto; }
.modal h3 { margin: 0 0 6px; font-size: 17px; }
.score-input { width: 64px; padding: 4px 6px; border: 1px solid #ccc; border-radius: 4px; }
.comment-input { width: 100%; min-width: 140px; padding: 4px 6px; border: 1px solid #ccc; border-radius: 4px; }
.title-cell { max-width: 260px; }
#printArea { display: none; }
@media print {
  :global(.navbar), .container, .overlay { display: none !important; }
  #printArea { display: block !important; padding: 10mm; }
  #printArea h2 { font-size: 20px; margin: 0 0 12px; }
  #printArea table { width: 100%; border-collapse: collapse; font-size: 13px; }
  #printArea th, #printArea td { border: 1px solid #666; padding: 6px 8px; }
}
</style>
