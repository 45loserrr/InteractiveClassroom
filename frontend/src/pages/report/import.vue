<script setup>
import { computed, onMounted, ref } from 'vue'
import { get } from '@/api/http'
import { getLoginUser, logout } from '@/utils/auth'
import { reportCsv, useReportPrint } from '@/utils/reportPages'
import '@/assets/report-tools.css'

const types = {
  member: { name: '课堂名单', columns: ['账号', '学号'], example: ['stu01', '20260001'] },
  exercise: { name: '题库题目', columns: ['题干', 'A', 'B', 'C', 'D', '答案', '解析'],
    example: ['Java 中哪个关键字用于继承？', 'extends', 'implements', 'return', 'static', 'A', 'extends 用于继承类。'] }
}
const user = getLoginUser()

const classrooms = ref([])
const classroomId = ref('')
const type = ref('member')
const uploadForm = ref(null)
const fileInput = ref(null)
const uploading = ref(false)
const uploadStatus = ref('')
const filterType = ref('')
const filterStatus = ref('-1')
const filterClass = ref('0')
const sortBy = ref('time')
const searching = ref(false)
const tasks = ref(null)
const taskStatus = ref('')
const tasksPage = ref(1)
const activeTask = ref(null)
const detailShown = ref(false)
const { printDate, printReport } = useReportPrint()
let detailRequest = 0

const templateHint = computed(() => {
  const hint = type.value === 'member' ? '名单账号需已注册。' : '每题填写四个选项，解析可留空。'
  return hint + ' 每次上传 1–200 行，文件为 UTF-8 CSV，最大 256 KB。'
})
const tasksPageCount = computed(() => (tasks.value ? Math.ceil(tasks.value.length / 10) : 0))
const taskInfo = computed(() => {
  const task = activeTask.value
  if (!task) return ''
  return [typeName(task.type), task.classroomName, task.createTime, '共 ' + task.total + ' 行',
    '成功 ' + task.success + ' 行', '失败 ' + task.fail + ' 行', '耗时 ' + task.elapsedMs + ' ms'].filter(Boolean).join(' · ')
})
const successChart = computed(() => {
  const task = activeTask.value
  if (!task) return []
  const total = task.total
  const successRate = total ? Math.round(task.success * 1000 / total) / 10 : 0
  const failRate = total ? Math.round(task.fail * 1000 / total) / 10 : 0
  return [
    { label: '成功率', value: successRate, suffix: '%' },
    { label: '失败率', value: failRate, suffix: '%' }
  ]
})
const reasonChart = computed(() => {
  const task = activeTask.value
  if (!task) return []
  return Object.entries(task.failureReasons || {}).map(([reason, count]) => ({ label: reason, value: count, suffix: ' 行' }))
})
const reasonMax = computed(() => (activeTask.value ? activeTask.value.fail : 0))
const reasonHint = computed(() => {
  const task = activeTask.value
  if (!task) return ''
  return task.fail ? '' : '暂无失败记录。'
})
const hasFailures = computed(() => (activeTask.value ? activeTask.value.failRows.length > 0 : false))
const failureRows = computed(() => {
  const task = activeTask.value
  if (!task) return []
  return task.failRows.map((row) => [row.line || '—', row.field, row.reason, row.values.join(' · ')])
})
const failuresHidden = computed(() => activeTask.value !== null && !hasFailures.value)
const failHint = computed(() => {
  const task = activeTask.value
  if (!task) return ''
  return hasFailures.value ? '' : '暂无失败行。'
})
const saveSuccessDisabled = computed(() => (activeTask.value ? !activeTask.value.successRows.length : false))
const saveFailureDisabled = computed(() => (activeTask.value ? !hasFailures.value : false))

function typeName(value) {
  return types[value]?.name || value
}

function loadClassrooms() {
  get('/api/classroom/list?teacherId=' + user.userId).then((result) => {
    classrooms.value = result.data
  }).catch(() => {})
}

function downloadTemplate() {
  const template = types[type.value]
  reportCsv(template.name + '模板', template.columns, [template.example])
}

async function handleUpload() {
  if (uploading.value || !window.confirm('校验并写入通过校验的行？')) return
  const payload = new FormData(uploadForm.value)
  uploading.value = true
  uploadStatus.value = '正在导入…'
  try {
    const response = await fetch('/api/import/upload', {
      method: 'POST',
      headers: { token: getLoginUser().token },
      body: payload
    })
    const result = await response.json()
    if (result.code === 401) logout()
    if (result.code !== 200) {
      uploadStatus.value = result.msg || '上传失败。'
      return
    }
    uploadStatus.value = '导入完成。成功 ' + result.data.success + ' 行，失败 ' + result.data.fail + ' 行。'
    if (fileInput.value) fileInput.value.value = ''
    await Promise.all([loadTasks(), showTask(result.data.id)])
  } catch (error) {
    uploadStatus.value = '上传失败，请检查文件和网络。'
  } finally {
    uploading.value = false
  }
}

async function loadTasks() {
  if (searching.value) return
  const query = new URLSearchParams({ type: filterType.value, status: filterStatus.value,
    classroomId: filterClass.value, sortBy: sortBy.value })
  searching.value = true
  try {
    const result = await get('/api/import/tasks?' + query.toString())
    if (!result.data.length) {
      taskStatus.value = '暂无导入任务。'
    } else {
      taskStatus.value = '共 ' + result.data.length + ' 条任务。'
    }
    tasks.value = result.data
    tasksPage.value = 1
  } catch (error) {
    taskStatus.value = error.message
  } finally {
    searching.value = false
  }
}

async function showTask(id) {
  const request = ++detailRequest
  try {
    const result = await get('/api/import/detail?id=' + id)
    if (request !== detailRequest) return
    activeTask.value = result.data
    detailShown.value = true
  } catch {}
}

function saveSuccess() {
  const task = activeTask.value
  if (!task) return
  reportCsv('导入成功-' + task.id, task.columns, task.successRows.map((row) => row.values))
}

function saveFailure() {
  const task = activeTask.value
  if (!task) return
  reportCsv('导入失败-' + task.id, ['行号', '字段', '原因', '原始内容'],
    task.failRows.map((row) => [row.line, row.field, row.reason, row.values.join(' · ')]))
}

onMounted(() => {
  loadClassrooms()
  loadTasks()
})
</script>

<template>
  <main class="container">
    <h1 class="page-title">导入导出中心</h1>
    <p class="print-date">{{ printDate }}</p>
    <form id="upload" ref="uploadForm" class="card no-print" @submit.prevent="handleUpload">
      <fieldset id="uploadFields" style="border:0;padding:0;margin:0" :disabled="uploading">
        <div class="report-grid">
          <label>目标课堂<select id="classroom" name="classroomId" class="input" required v-model="classroomId"><option value="">请选择课堂</option><option v-for="c in classrooms" :key="c.id" :value="String(c.id)">{{ c.name }}</option></select></label>
          <label>CSV 模板<select id="type" name="type" class="input" v-model="type"><option value="member">课堂名单</option><option value="exercise">题库题目</option></select></label>
        </div>
        <p id="templateHint">{{ templateHint }}</p>
        <p><label>选择文件 <input type="file" id="file" name="file" accept=".csv,text/csv" required ref="fileInput"></label></p>
        <div class="report-actions">
          <button type="button" id="template" class="btn" @click="downloadTemplate">下载模板</button>
          <button class="btn btn-primary">校验并导入</button>
          <router-link to="/report/index">签到与答题导出</router-link>
          <router-link to="/report/custom">自定义报表</router-link>
        </div>
      </fieldset>
      <p id="uploadStatus" role="status">{{ uploadStatus }}</p>
    </form>

    <section class="card no-print">
      <h2>导入任务</h2>
      <form id="filters" class="report-actions" @submit.prevent="loadTasks">
        <label>类型<select class="input" id="filterType" v-model="filterType"><option value="">全部</option><option value="member">课堂名单</option><option value="exercise">题库题目</option></select></label>
        <label>状态<select class="input" id="filterStatus" v-model="filterStatus"><option value="-1">全部</option><option value="1">全部成功</option><option value="2">有失败行</option></select></label>
        <label>课堂<select class="input" id="filterClass" v-model="filterClass"><option value="0">全部课堂</option><option v-for="c in classrooms" :key="c.id" :value="String(c.id)">{{ c.name }}</option></select></label>
        <label>排序<select class="input" id="sortBy" v-model="sortBy"><option value="time">提交时间</option><option value="rows">总行数</option><option value="status">状态</option></select></label>
        <button class="btn" id="search" :disabled="searching">查询</button>
      </form>
      <p id="taskStatus" role="status">{{ taskStatus }}</p>
      <div class="report-scroll"><table class="table" id="tasks">
        <template v-if="tasks !== null">
          <thead>
            <tr><th scope="col">时间</th><th scope="col">类型</th><th scope="col">课堂</th><th scope="col">状态</th><th scope="col">总行数</th><th scope="col">详情</th></tr>
          </thead>
          <tbody>
            <tr v-for="(task, index) in tasks" :key="task.id ?? index" :class="{ 'outside-page': Math.floor(index / 10) + 1 !== tasksPage }">
              <td>{{ task.createTime }}</td>
              <td>{{ typeName(task.type) }}</td>
              <td>{{ task.classroomName || '—' }}</td>
              <td>{{ task.status === 1 ? '全部成功' : task.status === 2 ? '有失败行' : '处理中' }}</td>
              <td>{{ task.total }}</td>
              <td><button class="btn" @click="showTask(task.id)">查看</button></td>
            </tr>
          </tbody>
        </template>
      </table></div>
      <div class="report-actions" id="pages">
        <template v-if="tasksPageCount > 1">
          <button class="btn" :disabled="tasksPage === 1" @click="tasksPage = tasksPage - 1">上一页</button>
          <span>第 {{ tasksPage }} / {{ tasksPageCount }} 页</span>
          <button class="btn" :disabled="tasksPage === tasksPageCount" @click="tasksPage = tasksPage + 1">下一页</button>
        </template>
      </div>
    </section>

    <section class="card" id="detail" :hidden="!detailShown">
      <h2 id="detailTitle">{{ activeTask ? '导入回执 #' + activeTask.id : '导入回执' }}</h2>
      <p id="taskInfo">{{ taskInfo }}</p>
      <div class="report-actions no-print">
        <button class="btn" id="saveSuccess" :disabled="saveSuccessDisabled" @click="saveSuccess">下载成功行</button>
        <button class="btn" id="saveFailure" :disabled="saveFailureDisabled" @click="saveFailure">下载失败行</button>
        <button class="btn" id="print" @click="printReport">打印回执</button>
      </div>
      <div class="report-grid">
        <div><h3>导入结果</h3><ul class="report-chart" id="successRate">
          <li v-for="(row, index) in successChart" :key="index" :title="row.label + ' ' + row.value + row.suffix"><span>{{ row.label }}</span><progress :max="100" :value="row.value" :aria-label="row.label"></progress><span>{{ row.value }}{{ row.suffix }}</span></li>
        </ul></div>
        <div><h3>失败原因</h3><ul class="report-chart" id="reasons">
          <li v-for="(row, index) in reasonChart" :key="index" :title="row.label + ' ' + row.value + row.suffix"><span>{{ row.label }}</span><progress :max="reasonMax || 1" :value="row.value" :aria-label="row.label"></progress><span>{{ row.value }}{{ row.suffix }}</span></li>
        </ul><p id="reasonHint">{{ reasonHint }}</p></div>
      </div>
      <h3>失败明细</h3>
      <div class="report-scroll"><table class="table" id="failures" :hidden="failuresHidden">
        <template v-if="activeTask">
          <thead>
            <tr><th scope="col">行号</th><th scope="col">字段</th><th scope="col">原因</th><th scope="col">原始内容</th></tr>
          </thead>
          <tbody>
            <tr v-for="(row, index) in failureRows" :key="index"><td v-for="(cell, cellIndex) in row" :key="cellIndex">{{ cell }}</td></tr>
          </tbody>
        </template>
      </table></div>
      <p id="failHint">{{ failHint }}</p>
    </section>
  </main>
</template>
