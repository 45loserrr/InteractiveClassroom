<script setup>
import { computed, nextTick, onMounted, reactive, ref } from 'vue'
import { useRoute } from 'vue-router'
import { del, download, get, post, put } from '@/api/http'

const route = useRoute()

const classrooms = ref([])
const classroomsLoaded = ref(false)
const currentClassroomId = ref(0)
const copyTargetId = ref(0)
const classroomTip = ref('正在加载课堂…')

const form = reactive({
  editingId: '',
  qType: 'single',
  qDiff: 'normal',
  qTitle: '',
  optA: '',
  optB: '',
  optC: '',
  optD: '',
  ans: 'A',
  qKnow: '',
  qAnalysis: ''
})
const saving = ref(false)
const formTip = ref('')

const filter = reactive({
  kw: '',
  type: '',
  diff: '',
  know: '',
  scope: 'current',
  sort: 'id',
  order: 'desc'
})

const bankRows = ref([])
const bankLoading = ref(true)
const bankError = ref('')
const bankLoaded = ref(false)
const bankEmptyVisible = ref(false)
const pickedIds = ref([])
const pickAll = ref(false)
const statsMap = ref({})

const statsVisible = ref(false)
const statsScope = ref('')
const statsCells = ref([])
const statsBars = ref([])
const statsDetails = ref([])
const statsCardEl = ref(null)
const printArea = ref(null)

const isEditing = computed(() => !!form.editingId)
const isJudge = computed(() => form.qType === 'judge')
const formTitle = computed(() => (isEditing.value ? '编辑题目（编号 ' + form.editingId + '）' : '发布新题目'))
const saveText = computed(() => (isEditing.value ? '保存修改' : '发布题目'))
const pickInfo = computed(() => '已选 ' + pickedIds.value.length + ' 道')
const bankCountText = computed(() => (bankLoaded.value ? '共 ' + bankRows.value.length + ' 道' : ''))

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

function findClassroom(id) {
  for (let i = 0; i < classrooms.value.length; i++) {
    if (classrooms.value[i].id === id) {
      return classrooms.value[i]
    }
  }
  return null
}

function getQueryId() {
  return Number(route.query.classroomId || 0)
}

async function loadClassrooms() {
  try {
    const res = await get('/api/classroom/list?sortBy=id&order=desc')
    classrooms.value = res.data || []
    classroomsLoaded.value = true
    if (classrooms.value.length === 0) {
      currentClassroomId.value = 0
      copyTargetId.value = 0
      classroomTip.value = '还没有课堂，请先到「建课」页面建一节。'
      return
    }
    const wanted = getQueryId() || Number(localStorage.getItem('classroomId') || 0)
    let exists = false
    for (let k = 0; k < classrooms.value.length; k++) {
      if (classrooms.value[k].id === wanted) {
        exists = true
      }
    }
    currentClassroomId.value = exists ? wanted : classrooms.value[0].id
    copyTargetId.value = currentClassroomId.value
    const current = findClassroom(currentClassroomId.value)
    classroomTip.value = '当前：' + (current ? current.name : '')
      + '　口令：' + (current ? current.code : '')
    localStorage.setItem('classroomId', String(currentClassroomId.value))
    loadBank()
  } catch (error) {
    classroomTip.value = '课堂加载失败：' + ((error && error.message) || '请求失败')
  }
}

function switchClassroom(event) {
  if (event) {
    currentClassroomId.value = Number(event.target.value)
  }
  localStorage.setItem('classroomId', String(currentClassroomId.value))
  copyTargetId.value = currentClassroomId.value
  const current = findClassroom(currentClassroomId.value)
  classroomTip.value = '当前：' + (current ? current.name : '')
    + '　口令：' + (current ? current.code : '')
  cancelEdit()
  loadBank()
}

function onTypeChange(event) {
  if (event) {
    form.qType = event.target.value
  }
  const judge = form.qType === 'judge'
  if (judge) {
    if (!form.optA) {
      form.optA = '正确'
    }
    if (!form.optB) {
      form.optB = '错误'
    }
    form.optC = ''
    form.optD = ''
  }
}

function gatherQuestion() {
  const options = []
  const ids = ['optA', 'optB']
  if (form.qType !== 'judge') {
    ids.push('optC', 'optD')
  }
  for (let i = 0; i < ids.length; i++) {
    const value = form[ids[i]].trim()
    if (!value) {
      return { error: '四个选项（判断题两个）都要填，' + ids[i].replace('opt', '选项 ') + ' 现在是空的' }
    }
    options.push(value)
  }
  if (!['A', 'B', 'C', 'D'].includes(form.ans)) {
    return { error: '请点右侧单选钮标出正确答案' }
  }
  return {
    title: form.qTitle.trim(),
    options: options.join('|'),
    answer: form.ans,
    analysis: form.qAnalysis.trim(),
    type: form.qType,
    difficulty: form.qDiff,
    knowledge: form.qKnow.trim()
  }
}

function clearForm() {
  form.editingId = ''
  form.qTitle = ''
  form.optA = ''
  form.optB = ''
  form.optC = ''
  form.optD = ''
  form.qAnalysis = ''
  form.qKnow = ''
  form.qType = 'single'
  form.qDiff = 'normal'
  form.ans = 'A'
}

function cancelEdit() {
  clearForm()
  formTip.value = ''
}

async function saveQuestion() {
  const editingId = form.editingId
  const q = gatherQuestion()
  if (q.error) {
    alert(q.error)
    return
  }
  if (!q.title) {
    alert('题干不能为空')
    return
  }
  q.classroomId = currentClassroomId.value
  const url = editingId ? '/api/exercise/' + editingId : '/api/exercise'
  saving.value = true
  try {
    if (editingId) {
      await put(url, q)
    } else {
      await post(url, q)
    }
  } catch (error) {
    saving.value = false
    return
  }
  saving.value = false
  formTip.value = editingId
    ? '已保存修改'
    : '已发布到「' + (findClassroom(currentClassroomId.value) || {}).name + '」'
  clearForm()
  loadBank()
}

function editQuestion(id) {
  let row = null
  for (let i = 0; i < bankRows.value.length; i++) {
    if (bankRows.value[i].id === id) {
      row = bankRows.value[i]
    }
  }
  if (!row) {
    return
  }
  const options = String(row.options || '').split('|')
  form.editingId = row.id
  form.qTitle = row.title || ''
  form.optA = options[0] || ''
  form.optB = options[1] || ''
  form.optC = options[2] || ''
  form.optD = options[3] || ''
  form.qAnalysis = row.analysis || ''
  form.qKnow = row.knowledge || ''
  form.qType = row.type || 'single'
  form.qDiff = row.difficulty || 'normal'
  onTypeChange()
  const answer = row.answer || 'A'
  if (['A', 'B', 'C', 'D'].includes(answer)) {
    form.ans = answer
  }
  formTip.value = '正在编辑：' + row.title
  window.scrollTo({ top: 0, behavior: 'smooth' })
}

async function deleteQuestion(id) {
  if (!confirm('删除这道题？这道题的答题记录会一起删掉，删了不能恢复。')) {
    return
  }
  try {
    await del('/api/exercise/' + id)
    await loadBank()
  } catch (error) {
  }
}

function buildBankQuery() {
  const params = []
  if (filter.scope === 'current') {
    params.push('classroomId=' + currentClassroomId.value)
  }
  const kw = filter.kw.trim()
  if (kw) {
    params.push('keyword=' + encodeURIComponent(kw))
  }
  if (filter.type) {
    params.push('type=' + encodeURIComponent(filter.type))
  }
  if (filter.diff) {
    params.push('difficulty=' + encodeURIComponent(filter.diff))
  }
  const k = filter.know.trim()
  if (k) {
    params.push('knowledge=' + encodeURIComponent(k))
  }
  params.push('sortBy=' + encodeURIComponent(filter.sort))
  params.push('order=' + encodeURIComponent(filter.order))
  return params.join('&')
}

async function loadBank() {
  if (!currentClassroomId.value) {
    return
  }
  bankLoading.value = true
  bankError.value = ''
  try {
    const res = await get('/api/exercise/bank?' + buildBankQuery())
    bankRows.value = res.data || []
    renderBank()
  } catch (error) {
    bankError.value = (error && error.message) || '请求失败'
  } finally {
    bankLoading.value = false
  }
}

function renderBank() {
  bankLoaded.value = true
  bankEmptyVisible.value = bankRows.value.length === 0
  pickAll.value = false
  pickedIds.value = []
}

function typeText(type) {
  return type === 'judge' ? '判断题' : '单选题'
}

function diffText(d) {
  if (d === 'easy') {
    return '简单'
  }
  if (d === 'hard') {
    return '困难'
  }
  return '中等'
}

function diffClass(d) {
  if (d === 'easy') {
    return 'tag-easy'
  }
  if (d === 'hard') {
    return 'tag-hard'
  }
  return ''
}

function cut(text, max) {
  const s = String(text || '')
  return s.length > max ? s.substring(0, max) + '…' : s
}

function statOf(id) {
  return statsMap.value[id] || null
}

function onSortChange(event) {
  filter.sort = event.target.value
  loadBank()
}

function onOrderChange(event) {
  filter.order = event.target.value
  loadBank()
}

function resetFilter() {
  filter.kw = ''
  filter.type = ''
  filter.diff = ''
  filter.know = ''
  filter.scope = 'current'
  filter.sort = 'id'
  filter.order = 'desc'
  loadBank()
}

function toggleAll(event) {
  const checked = event && event.target ? event.target.checked : pickAll.value
  pickedIds.value = checked ? bankRows.value.map(function (row) { return row.id }) : []
}

function copySelected() {
  const ids = pickedIds.value.slice()
  if (ids.length === 0) {
    alert('先勾选要复制的题')
    return
  }
  copyTo(ids)
}

function copyOne(id) {
  copyTo([id])
}

async function copyTo(ids) {
  const target = Number(copyTargetId.value)
  if (!target) {
    alert('没有目标课堂，先去建课')
    return
  }
  const targetName = (findClassroom(target) || {}).name
  if (!confirm('把 ' + ids.length + ' 道题复制到「' + targetName + '」？原题不动。')) {
    return
  }
  try {
    const res = await post('/api/exercise/copy', { exerciseIds: ids, targetClassroomId: target })
    alert('已复制 ' + ((res.data && res.data.copied) || ids.length) + ' 道到「' + targetName + '」')
    await loadBank()
  } catch (error) {
  }
}

async function exportBank(mode) {
  const url = '/api/exercise/export?' + buildBankQuery() + '&mode=' + mode
  try {
    await download(url, mode === 'student' ? '题库-学生版.csv' : '题库-答案版.csv')
  } catch (error) {
  }
}

function printBank() {
  if (bankRows.value.length === 0) {
    alert('当前没有题目可以打印')
    return
  }
  let html = '<h2>题目卡 · ' + escapeHtml((findClassroom(currentClassroomId.value) || {}).name || '')
    + '</h2><p>共 ' + bankRows.value.length + ' 道　打印日期：' + today() + '</p>'
  for (let i = 0; i < bankRows.value.length; i++) {
    const row = bankRows.value[i]
    const options = String(row.options || '').split('|')
    html += '<div class="q"><h4>' + (i + 1) + '. ' + escapeHtml(row.title)
      + '　<span>[' + typeText(row.type) + ' / ' + diffText(row.difficulty)
      + (row.knowledge ? ' / ' + escapeHtml(row.knowledge) : '') + ']</span></h4>'
    for (let j = 0; j < options.length; j++) {
      html += '<div>' + String.fromCharCode(65 + j) + '. ' + escapeHtml(options[j]) + '</div>'
    }
    html += '<div>答案：' + escapeHtml(row.answer) + '　解析：' + escapeHtml(row.analysis || '—') + '</div></div>'
  }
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
  return { label: label, value: value == null ? 0 : value, percent: percent, tip: tip }
}

async function showStats() {
  let url = '/api/exercise/stats'
  if (filter.scope === 'current') {
    url += '?classroomId=' + currentClassroomId.value
  }
  try {
    const res = await get(url)
    const data = res.data || {}
    const map = {}
    const details = data.details || []
    for (let i = 0; i < details.length; i++) {
      map[details[i].id] = details[i]
    }
    statsMap.value = map
    statsScope.value = data.scope || ''
    statsCells.value = [
      statCell('题目总数', data.total),
      statCell('答题条数', data.answerCount),
      statCell('答对条数', data.rightCount),
      statCell('总体正确率', (data.accuracy || 0) + '%')
    ]
    const bars = []
    const typeCount = data.typeCount || {}
    Object.keys(typeCount).forEach(function (key) {
      bars.push(barLine('题型 · ' + typeText(key), typeCount[key], data.total || 1, '题目数量'))
    })
    const diffCount = data.difficultyCount || {}
    Object.keys(diffCount).forEach(function (key) {
      bars.push(barLine('难度 · ' + diffText(key), diffCount[key], data.total || 1, '题目数量'))
    })
    const knowCount = data.knowledgeCount || []
    for (let n = 0; n < knowCount.length; n++) {
      const item = knowCount[n]
      bars.push(barLine('知识点 · ' + (item.k || '未设置'), item.n, data.total || 1, '题目数量'))
    }
    statsBars.value = bars
    statsDetails.value = details
    statsVisible.value = true
    nextTick(function () {
      if (statsCardEl.value) {
        statsCardEl.value.scrollIntoView({ behavior: 'smooth', block: 'start' })
      }
    })
    renderBank()
  } catch (error) {
  }
}

onMounted(loadClassrooms)
</script>

<template>
  <div class="container">
    <h1 class="page-title">题库管理与发题</h1>

    <div class="card">
      <h2>当前课堂</h2>
      <div class="filter-row">
        <div class="form-row" style="flex:1; min-width:240px;">
          <label for="classroomSelect">发到哪节课</label>
          <select class="input" id="classroomSelect" v-model="currentClassroomId" @change="switchClassroom">
            <option v-if="classroomsLoaded && classrooms.length === 0" :value="0">还没有课堂，先去建课</option>
            <option v-for="c in classrooms" :key="c.id" :value="c.id">{{ c.name }}（{{ c.term || '未填学期' }}{{ c.status === 0 ? '·已结课' : '' }}）</option>
          </select>
        </div>
        <div class="form-row">
          <label>&nbsp;</label>
          <button class="btn" @click="loadClassrooms">刷新课堂</button>
        </div>
      </div>
      <p class="muted" id="classroomTip">{{ classroomTip }}</p>
    </div>

    <div class="card">
      <h2 id="formTitle">{{ formTitle }}</h2>
      <input type="hidden" id="editingId" :value="form.editingId">

      <div class="two-col">
        <div class="form-row">
          <label for="qType">题型</label>
          <select class="input" id="qType" v-model="form.qType" @change="onTypeChange">
            <option value="single">单选题（4 个选项）</option>
            <option value="judge">判断题（2 个选项：正确 / 错误）</option>
          </select>
        </div>
        <div class="form-row">
          <label for="qDiff">难度</label>
          <select class="input" id="qDiff" v-model="form.qDiff">
            <option value="easy">简单</option>
            <option value="normal">中等</option>
            <option value="hard">困难</option>
          </select>
        </div>
      </div>

      <div class="form-row">
        <label for="qTitle">题干</label>
        <textarea class="input" id="qTitle" maxlength="500" placeholder="例如：下列关于软件需求的说法，正确的是（　）" v-model="form.qTitle"></textarea>
      </div>

      <div class="form-row">
        <label>选项</label>
        <div class="opt-row"><span class="opt-key">A</span><input class="input" id="optA" maxlength="200" placeholder="选项 A" v-model="form.optA"><span class="muted-small">答案 <input type="radio" name="ans" value="A" v-model="form.ans"></span></div>
        <div class="opt-row"><span class="opt-key">B</span><input class="input" id="optB" maxlength="200" placeholder="选项 B" v-model="form.optB"><span class="muted-small">答案 <input type="radio" name="ans" value="B" v-model="form.ans"></span></div>
        <div class="opt-row" id="rowC" v-show="!isJudge"><span class="opt-key">C</span><input class="input" id="optC" maxlength="200" placeholder="选项 C" v-model="form.optC"><span class="muted-small">答案 <input type="radio" name="ans" value="C" v-model="form.ans"></span></div>
        <div class="opt-row" id="rowD" v-show="!isJudge"><span class="opt-key">D</span><input class="input" id="optD" maxlength="200" placeholder="选项 D" v-model="form.optD"><span class="muted-small">答案 <input type="radio" name="ans" value="D" v-model="form.ans"></span></div>
        <p class="muted-small">点右侧单选钮标出正确答案。判断题为 A=正确、B=错误。</p>
      </div>

      <div class="two-col">
        <div class="form-row">
          <label for="qKnow">知识点</label>
          <input class="input" id="qKnow" maxlength="100" placeholder="例如：需求分析" v-model="form.qKnow">
        </div>
        <div class="form-row">
          <label for="qAnalysis">解析（学生端不下发）</label>
          <input class="input" id="qAnalysis" maxlength="500" placeholder="讲评要点，可留空" v-model="form.qAnalysis">
        </div>
      </div>

      <div class="btn-row">
        <button class="btn btn-primary" id="saveQBtn" :disabled="saving" @click="saveQuestion">{{ saveText }}</button>
        <button class="btn" id="cancelEditBtn" @click="cancelEdit" v-show="isEditing">取消编辑</button>
        <span class="muted" id="formTip">{{ formTip }}</span>
      </div>
    </div>

    <div class="card">
      <h2>题库 <span class="muted" id="bankCount">{{ bankCountText }}</span></h2>

      <div class="filter-row" style="margin-bottom: 12px;">
        <div class="form-row" style="flex:1; min-width:200px;">
          <label for="kw">题干关键词</label>
          <input class="input" id="kw" placeholder="模糊匹配题干" v-model="filter.kw" @keydown.enter="loadBank">
        </div>
        <div class="form-row">
          <label for="ftType">题型</label>
          <select class="input" id="ftType" v-model="filter.type">
            <option value="">全部</option>
            <option value="single">单选题</option>
            <option value="judge">判断题</option>
          </select>
        </div>
        <div class="form-row">
          <label for="ftDiff">难度</label>
          <select class="input" id="ftDiff" v-model="filter.diff">
            <option value="">全部</option>
            <option value="easy">简单</option>
            <option value="normal">中等</option>
            <option value="hard">困难</option>
          </select>
        </div>
        <div class="form-row">
          <label for="ftKnow">知识点</label>
          <input class="input" id="ftKnow" placeholder="如 需求" v-model="filter.know">
        </div>
        <div class="form-row">
          <label for="ftScope">范围</label>
          <select class="input" id="ftScope" v-model="filter.scope">
            <option value="current">当前课堂</option>
            <option value="all">我的全部课堂</option>
          </select>
        </div>
        <div class="form-row">
          <label for="ftSort">排序</label>
          <select class="input" id="ftSort" v-model="filter.sort" @change="onSortChange">
            <option value="id">按编号</option>
            <option value="title">按题干</option>
            <option value="difficulty">按难度</option>
            <option value="type">按题型</option>
            <option value="knowledge">按知识点</option>
          </select>
        </div>
        <div class="form-row">
          <label for="ftOrder">方向</label>
          <select class="input" id="ftOrder" v-model="filter.order" @change="onOrderChange">
            <option value="desc">倒序</option>
            <option value="asc">正序</option>
          </select>
        </div>
        <div class="form-row">
          <label>&nbsp;</label>
          <button class="btn btn-primary" @click="loadBank()">查询</button>
        </div>
      </div>

      <div class="btn-row" style="margin-bottom: 12px;">
        <button class="btn" @click="resetFilter">重置</button>
        <button class="btn" @click="exportBank('answer')">导出题库（答案版）</button>
        <button class="btn" @click="exportBank('student')">导出题库（学生版）</button>
        <button class="btn" @click="printBank">打印题目卡</button>
        <button class="btn" @click="showStats">题库统计</button>
      </div>

      <div class="btn-row" style="margin-bottom: 10px;">
        <span class="muted" id="pickInfo">{{ pickInfo }}</span>
        <select class="input" id="copyTarget" style="max-width:220px;" v-model="copyTargetId">
          <option v-if="classroomsLoaded && classrooms.length === 0" :value="0">没有目标课堂</option>
          <option v-for="c in classrooms" :key="c.id" :value="c.id">{{ c.name }}（{{ c.term || '未填学期' }}{{ c.status === 0 ? '·已结课' : '' }}）</option>
        </select>
        <button class="btn" @click="copySelected">复制所选到目标课堂</button>
      </div>

      <table class="table">
        <thead>
        <tr>
          <th style="width:34px;"><input type="checkbox" id="pickAll" v-model="pickAll" @change="toggleAll"></th>
          <th>编号</th>
          <th>课堂</th>
          <th>题型</th>
          <th>难度</th>
          <th>知识点</th>
          <th>题干</th>
          <th>答案</th>
          <th>答题数</th>
          <th>正确率</th>
          <th style="min-width:130px;">操作</th>
        </tr>
        </thead>
        <tbody id="bankBody">
        <tr v-if="bankLoading"><td colspan="11" class="muted">正在加载…</td></tr>
        <tr v-else-if="bankError"><td colspan="11" class="muted">加载失败：{{ bankError }}</td></tr>
        <tr v-else-if="bankRows.length === 0"><td colspan="11" class="muted">没有符合条件的题目</td></tr>
        <template v-else>
          <tr v-for="row in bankRows" :key="row.id">
            <td><input type="checkbox" class="pick" :value="row.id" v-model="pickedIds"></td>
            <td>{{ row.id }}</td>
            <td>{{ row.classroomName || '' }}</td>
            <td>{{ typeText(row.type) }}</td>
            <td><span class="tag" :class="diffClass(row.difficulty)">{{ diffText(row.difficulty) }}</span></td>
            <td>{{ row.knowledge || '—' }}</td>
            <td class="title-cell" :title="row.title">{{ cut(row.title, 46) }}</td>
            <td>{{ row.answer || '' }}</td>
            <td>{{ statOf(row.id) ? statOf(row.id).answerCount : '—' }}</td>
            <td>{{ statOf(row.id) ? statOf(row.id).accuracy + '%' : '—' }}</td>
            <td>
              <button class="link-btn" @click="editQuestion(row.id)">编辑</button>
              <button class="link-btn" @click="copyOne(row.id)">复制</button>
              <button class="link-btn danger" @click="deleteQuestion(row.id)">删除</button>
            </td>
          </tr>
        </template>
        </tbody>
      </table>
      <p class="empty-tip" id="bankEmpty" v-show="bankEmptyVisible">这个条件下没有题目，换个关键词或者先发一道。</p>
    </div>

    <div class="card" id="statsCard" v-show="statsVisible" ref="statsCardEl">
      <h2>题库统计 <span class="muted" id="statsScope">{{ statsScope }}</span></h2>
      <div class="stat-grid" id="statsGrid">
        <div class="stat-cell" v-for="(cell, index) in statsCells" :key="index">
          <div class="num">{{ cell.value }}</div>
          <div class="lbl">{{ cell.label }}</div>
        </div>
      </div>
      <div style="margin-top:14px;" id="statsBars">
        <div class="bar-line" v-for="(bar, index) in statsBars" :key="index">
          <div class="bar-label"><span>{{ bar.label }}</span><span>{{ bar.value }}</span></div>
          <div class="bar-track" :title="bar.tip"><div class="bar-fill" :style="{ width: bar.percent + '%' }"></div></div>
        </div>
      </div>
      <h2 style="margin-top:16px;">逐题正确率</h2>
      <table class="table">
        <thead><tr><th>编号</th><th>题干</th><th>题型</th><th>答题数</th><th>答对</th><th>正确率</th></tr></thead>
        <tbody id="statsDetail">
          <tr v-for="detail in statsDetails" :key="detail.id">
            <td>{{ detail.id }}</td>
            <td>{{ cut(detail.title, 40) }}</td>
            <td>{{ typeText(detail.type) }}</td>
            <td>{{ detail.answerCount }}</td>
            <td>{{ detail.rightCount }}</td>
            <td>{{ detail.accuracy }}%</td>
          </tr>
          <tr v-if="statsDetails.length === 0"><td colspan="6" class="muted">还没有答题记录</td></tr>
        </tbody>
      </table>
    </div>
  </div>

  <div id="printArea" ref="printArea"></div>
</template>

<style scoped>
.two-col { display: grid; grid-template-columns: 1fr 1fr; gap: 12px; }
.opt-row { display: grid; grid-template-columns: 24px 1fr 60px; gap: 8px; align-items: center; margin-bottom: 8px; }
.opt-key { font-weight: bold; color: #1a4f9c; text-align: center; }
.btn-row { display: flex; gap: 10px; flex-wrap: wrap; align-items: center; }
.btn-sm { padding: 4px 9px; font-size: 12px; }
.btn-danger { background: #fff0f0; border-color: #e5b4b4; color: #a33; }
.link-btn { background: none; border: none; padding: 0 6px 0 0; color: #1a73e8; cursor: pointer; font-size: 13px; font-family: inherit; }
.link-btn.danger { color: #a33; }
.filter-row { display: flex; gap: 10px; flex-wrap: wrap; align-items: flex-end; }
.filter-row .form-row { margin-bottom: 0; min-width: 130px; }
.empty-tip { color: #888; font-size: 13px; margin: 10px 0 0; }
.title-cell { max-width: 300px; }
.muted-small { color: #888; font-size: 12px; }
.tag-easy { background: #eefaf1; color: #256d36; }
.tag-hard { background: #fff0f0; color: #a33; }
.stat-grid { display: grid; grid-template-columns: repeat(auto-fill, minmax(140px, 1fr)); gap: 10px; }
.stat-cell { background: #f6f9ff; border: 1px solid #dbe8fb; border-radius: 6px; padding: 10px 12px; }
.stat-cell .num { font-size: 22px; font-weight: bold; color: #1a4f9c; }
.stat-cell .lbl { font-size: 12px; color: #666; }
.bar-line { margin-bottom: 10px; }
.bar-label { display: flex; justify-content: space-between; font-size: 13px; margin-bottom: 3px; }
.bar-track { height: 10px; background: #eee; border-radius: 5px; overflow: hidden; }
.bar-fill { height: 100%; background: #1a73e8; }
#printArea { display: none; }
@media print {
  :global(.navbar) { display: none !important; }
  .container { display: none !important; }
  #printArea { display: block !important; padding: 10mm; }
  #printArea :deep(h2) { font-size: 20px; margin: 0 0 12px; }
  #printArea :deep(.q) { margin-bottom: 14px; page-break-inside: avoid; }
  #printArea :deep(.q h4) { margin: 0 0 4px; font-size: 14px; }
  #printArea :deep(.q div) { margin: 2px 0; font-size: 13px; }
}
</style>
