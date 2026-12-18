<script setup>
import { onMounted, reactive, ref } from 'vue'
import { download, get } from '@/api/http'
import { getLoginUser } from '@/utils/auth'

const currentUser = getLoginUser()
const columns = ['account', 'realName', 'checkinTime', 'exerciseTitle', 'chooseOption', 'correct']
const options = ['A', 'B', 'C', 'D']

const filtersDisabled = ref(true)
const classroomSelect = ref('')
const manualClassroomId = ref('')
const keyword = ref('')
const startTime = ref('')
const endTime = ref('')
const classrooms = ref([])
const classroomPlaceholder = ref('正在读取课堂列表…')
const listHint = ref('')
const previewing = ref(false)
const exporting = ref(false)
const exportEnabled = ref(false)
const hasSavedClassroom = ref(Boolean(localStorage.getItem('classroomId')))
const summaryStatus = ref('预览报表后，在这里查看当前筛选结果的统计。')
const summaryError = ref(false)
const summaryVisible = ref(false)
const reportStatus = ref('请选择课堂并预览报表。')
const statusError = ref(false)
const tableVisible = ref(false)
const rows = ref([])
const summary = reactive({
  checkinRate: '',
  checkinCount: '',
  studentCount: '',
  correctRate: '',
  correctCount: '',
  answerCount: '',
  optionCount: {}
})

let previewParams = null

function setStatus(message, isError = false) {
  reportStatus.value = message
  statusError.value = isError
}

function clearPreview() {
  previewParams = null
  exportEnabled.value = false
  tableVisible.value = false
  rows.value = []
  summaryVisible.value = false
  summaryError.value = false
  summaryStatus.value = '预览报表后，在这里查看当前筛选结果的统计。'
  setStatus('请预览当前筛选条件。')
}

function showClassroomUnavailable() {
  classrooms.value = []
  classroomPlaceholder.value = '课堂列表暂不可用'
  classroomSelect.value = ''
  listHint.value = '可以刷新列表，或手动填写课堂 ID。'
}

async function loadClassrooms() {
  filtersDisabled.value = true
  listHint.value = '正在读取课堂列表…'
  try {
    let result
    try {
      result = await get('/api/classroom/list', { teacherId: currentUser.userId })
    } catch {
      showClassroomUnavailable()
      return
    }
    if (result.code !== 200 || !Array.isArray(result.data)) {
      showClassroomUnavailable()
      return
    }
    const list = result.data
    classrooms.value = list
    classroomPlaceholder.value = list.length ? '请选择课堂' : '暂无课堂'
    classroomSelect.value = ''
    listHint.value = list.length ? '' : '当前账号还没有创建课堂。'
  } finally {
    filtersDisabled.value = false
  }
}

function restoreClassroom(value) {
  const id = Number(value)
  if (!Number.isSafeInteger(id) || id <= 0) {
    return
  }
  const text = String(id)
  if (classrooms.value.some((classroom) => String(classroom.id) === text)) {
    classroomSelect.value = text
    manualClassroomId.value = ''
  } else {
    classroomSelect.value = ''
    manualClassroomId.value = text
  }
}

async function refreshClassrooms() {
  const classroomId = manualClassroomId.value || classroomSelect.value
  clearPreview()
  await loadClassrooms()
  restoreClassroom(classroomId)
}

function useSavedClassroom() {
  restoreClassroom(localStorage.getItem('classroomId'))
  clearPreview()
}

function handleFilterInput(event) {
  const target = event.target
  if (target.id === 'classroomSelect') {
    manualClassroomId.value = ''
  } else if (target.id === 'manualClassroomId') {
    manualClassroomId.value = target.value
    if (manualClassroomId.value) {
      classroomSelect.value = ''
    }
  }
  clearPreview()
}

function renderSummary(result) {
  if (result.code !== 200 || !result.data) {
    summaryError.value = true
    summaryStatus.value = result.msg || '统计读取失败，请重新预览。'
    return
  }
  const data = result.data
  summary.checkinRate = data.checkinRate
  summary.checkinCount = data.checkinCount
  summary.studentCount = data.studentCount
  summary.correctRate = data.correctRate
  summary.correctCount = data.correctCount
  summary.answerCount = data.answerCount
  summary.optionCount = data.optionCount
  summaryStatus.value = data.checkinCount || data.answerCount
    ? '统计按当前筛选结果计算，签到率以系统学生总数为基数。'
    : '当前筛选条件下暂无签到或答题数据。'
  summaryVisible.value = true
}

function formatTime(value) {
  if (!value) {
    return ''
  }
  const time = value.replace('T', ' ')
  return time.length === 16 ? time + ':00' : time
}

function settleResult(settled) {
  if (settled.status === 'fulfilled') {
    return settled.value
  }
  const error = settled.reason || {}
  return { code: error.code ?? 500, msg: error.message || '', data: error.data ?? null }
}

async function handleSubmit() {
  if (filtersDisabled.value) {
    return
  }
  const classroomId = Number(manualClassroomId.value || classroomSelect.value)
  if (!Number.isSafeInteger(classroomId) || classroomId <= 0) {
    setStatus('请选择课堂或填写正确的课堂 ID。', true)
    return
  }
  const start = formatTime(startTime.value)
  const end = formatTime(endTime.value)
  if (start && end && start > end) {
    setStatus('签到开始时间不能晚于结束时间。', true)
    return
  }
  const search = keyword.value.trim()
  const params = new URLSearchParams({ classroomId, keyword: search, start, end }).toString()
  clearPreview()
  filtersDisabled.value = true
  previewing.value = true
  setStatus('正在读取报表数据…')
  summaryStatus.value = '正在读取统计…'
  try {
    const [listSettled, summarySettled] = await Promise.allSettled([
      get('/api/report/list?' + params),
      get('/api/report/summary?' + params)
    ])
    const result = settleResult(listSettled)
    renderSummary(settleResult(summarySettled))
    if (result.code !== 200 || !Array.isArray(result.data)) {
      setStatus(result.code === 200 ? '报表数据格式不正确。' : result.msg || '报表读取失败。', true)
      return
    }
    if (result.data.length === 0) {
      setStatus(search || start || end ? '没有符合筛选条件的记录。' : '该课堂暂无签到/答题数据')
      return
    }
    rows.value = result.data
    tableVisible.value = true
    setStatus('共 ' + result.data.length + ' 条记录。')
    previewParams = params
    exportEnabled.value = true
  } finally {
    filtersDisabled.value = false
    previewing.value = false
  }
}

async function handleExport() {
  if (!previewParams || filtersDisabled.value) {
    return
  }
  filtersDisabled.value = true
  exporting.value = true
  setStatus('正在生成 CSV 文件…')
  try {
    const info = await download('/api/report/export?' + previewParams)
    if (!info.size) {
      throw new Error('导出的文件为空。')
    }
    setStatus('已导出 ' + info.filename + '。预览共 ' + rows.value.length + ' 条记录。')
  } catch (error) {
    setStatus(error.message || '导出失败，请稍后重试。', true)
  } finally {
    filtersDisabled.value = false
    exporting.value = false
  }
}

async function initReportPage() {
  await loadClassrooms()
  restoreClassroom(localStorage.getItem('classroomId'))
}

onMounted(initReportPage)
</script>

<template>
  <div class="container">
    <h1 class="page-title">报表筛选与导出</h1>
    <p><router-link to="/report/grades">成绩分析</router-link> · <router-link to="/report/import">导入导出中心</router-link> · <router-link to="/report/custom">自定义报表</router-link></p>

    <form class="card" id="reportForm" @submit.prevent="handleSubmit" @input="handleFilterInput">
      <fieldset class="report-filters" id="reportFilters" aria-label="报表筛选条件" :disabled="filtersDisabled">
        <div class="form-row">
          <label for="classroomSelect">我的课堂</label>
          <div class="classroom-row">
            <select class="input" id="classroomSelect" aria-describedby="listHint" v-model="classroomSelect">
              <option value="">{{ classroomPlaceholder }}</option>
              <option v-for="classroom in classrooms" :key="classroom.id" :value="String(classroom.id)">{{ classroom.name + '（口令 ' + classroom.code + '，ID ' + classroom.id + '）' }}</option>
            </select>
            <button class="btn" id="refreshButton" type="button" @click="refreshClassrooms">刷新列表</button>
          </div>
          <p class="list-hint" id="listHint" role="status">{{ listHint }}</p>
        </div>

        <div class="filter-grid">
          <div class="form-row">
            <label for="manualClassroomId">手动填写课堂 ID</label>
            <div class="classroom-row">
              <input class="input" id="manualClassroomId" type="number" min="1" step="1"
                     inputmode="numeric" placeholder="例如：1" :value="manualClassroomId">
              <button class="btn" id="savedClassroomButton" type="button" :disabled="!hasSavedClassroom" @click="useSavedClassroom">使用当前课堂</button>
            </div>
          </div>
          <div class="form-row">
            <label for="keyword">学生账号或姓名</label>
            <input class="input" id="keyword" type="search" placeholder="输入部分账号或姓名" v-model="keyword">
          </div>
          <div class="form-row">
            <label for="startTime">签到开始时间（含）</label>
            <input class="input" id="startTime" type="datetime-local" step="1" v-model="startTime">
          </div>
          <div class="form-row">
            <label for="endTime">签到结束时间（含）</label>
            <input class="input" id="endTime" type="datetime-local" step="1" v-model="endTime">
          </div>
        </div>

        <div class="report-actions">
          <button class="btn btn-primary" id="previewButton" type="submit">{{ previewing ? '正在读取…' : '预览报表' }}</button>
          <button class="btn" id="exportButton" type="button" :disabled="!exportEnabled" @click="handleExport">{{ exporting ? '正在导出…' : '导出 CSV' }}</button>
        </div>
      </fieldset>
    </form>

    <section class="card" aria-labelledby="summaryTitle">
      <h2 id="summaryTitle">统计图表</h2>
      <p class="preview-status" id="summaryStatus" role="status" :class="{ 'status-error': summaryError }">{{ summaryStatus }}</p>
      <div id="summaryCharts" :hidden="!summaryVisible">
        <div class="summary-rates">
          <div class="summary-metric">
            <span id="checkinRateLabel">签到率</span>
            <p><strong id="checkinRate">{{ summary.checkinRate }}%</strong></p>
            <progress class="summary-progress" id="checkinProgress" max="100" aria-labelledby="checkinRateLabel" :value="summary.checkinRate"></progress>
            <p id="checkinDetail">签到 {{ summary.checkinCount }} 人 / 系统学生 {{ summary.studentCount }} 人</p>
          </div>
          <div class="summary-metric">
            <span id="correctRateLabel">答题正确率</span>
            <p><strong id="correctRate">{{ summary.correctRate }}%</strong></p>
            <progress class="summary-progress" id="correctProgress" max="100" aria-labelledby="correctRateLabel" :value="summary.correctRate"></progress>
            <p id="correctDetail">答对 {{ summary.correctCount }} 条 / 答题 {{ summary.answerCount }} 条</p>
          </div>
        </div>
        <h3>选项分布</h3>
        <ul class="option-list" id="summaryOptions">
          <li v-for="option in options" :key="option">
            <span>{{ option }}</span>
            <progress class="summary-progress" :max="summary.answerCount || 1" :value="summary.optionCount[option]" aria-hidden="true"></progress>
            <span>{{ summary.optionCount[option] }} 次</span>
          </li>
        </ul>
      </div>
    </section>

    <section class="card" aria-labelledby="previewTitle">
      <h2 id="previewTitle">预览结果</h2>
      <p class="preview-status" id="reportStatus" role="status" :class="{ 'status-error': statusError }">{{ reportStatus }}</p>
      <div class="table-scroll" id="tableScroll" role="region" aria-label="报表数据" tabindex="0" :hidden="!tableVisible">
        <table class="report-table">
          <thead>
            <tr>
              <th scope="col">账号</th>
              <th scope="col">姓名</th>
              <th scope="col">签到时间</th>
              <th scope="col">题目</th>
              <th scope="col">选择</th>
              <th scope="col">是否正确</th>
            </tr>
          </thead>
          <tbody id="reportRows">
            <tr v-for="(row, index) in rows" :key="index">
              <td v-for="column in columns" :key="column">{{ row[column] ?? '' }}</td>
            </tr>
          </tbody>
        </table>
      </div>
    </section>
  </div>
</template>

<style scoped>
.report-filters {
  min-width: 0;
  margin: 0;
  padding: 0;
  border: 0;
}

.filter-grid {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  column-gap: 16px;
}

.classroom-row,
.report-actions {
  display: flex;
  align-items: center;
  gap: 10px;
}

.classroom-row .input {
  min-width: 0;
}

.classroom-row button {
  flex: none;
}

.report-actions {
  flex-wrap: wrap;
  margin-top: 4px;
}

.list-hint {
  margin: 7px 0 0;
  color: #666;
  font-size: 13px;
}

.preview-status {
  margin: 0;
  padding: 12px;
  border-radius: 6px;
  background: #f5f7fa;
}

.status-error {
  color: #a33;
}

.summary-rates {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 12px;
  margin-top: 12px;
}

.summary-metric {
  min-width: 0;
  padding: 12px;
  background: #f5f7fa;
  border-radius: 6px;
}

.summary-metric p {
  margin: 6px 0 0;
}

.summary-metric strong {
  font-size: 20px;
}

.summary-progress {
  display: block;
  width: 100%;
  height: 12px;
  margin-top: 6px;
  accent-color: #1a73e8;
}

.option-list {
  list-style: none;
  padding: 0;
  margin: 0;
}

.option-list li {
  display: grid;
  grid-template-columns: 1.5rem minmax(0, 1fr) minmax(3rem, auto);
  gap: 10px;
  align-items: center;
  margin: 8px 0;
}

.option-list progress {
  margin: 0;
}

.table-scroll {
  margin-top: 12px;
  overflow-x: auto;
}

.report-table {
  width: 100%;
  min-width: 620px;
  border-collapse: collapse;
}

.report-table th,
.report-table td {
  padding: 9px 10px;
  border-bottom: 1px solid #ddd;
  text-align: left;
  white-space: pre-wrap;
  overflow-wrap: anywhere;
}

.report-table th {
  background: #f5f7fa;
}

.report-table td:nth-child(3) {
  white-space: nowrap;
}

@media (max-width: 640px) {
  .filter-grid,
  .summary-rates {
    grid-template-columns: minmax(0, 1fr);
  }
}
</style>
