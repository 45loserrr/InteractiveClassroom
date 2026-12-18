<script setup>
import { computed, onMounted, ref } from 'vue'
import { del, get, put } from '@/api/http'
import { getLoginUser } from '@/utils/auth'
import { reportCsv, useReportPrint } from '@/utils/reportPages'
import '@/assets/report-tools.css'

const headers = ['账号', '姓名', '班级排名', '得分', '正确率', '异常']

const classrooms = ref([])
const classroomId = ref('')
const batchId = ref('0')
const keyword = ref('')
const sortBy = ref('score')
const batches = ref([])
const status = ref('请选择课堂并查询成绩。')
const activeClass = ref('')
const resultRows = ref([])
const grades = ref([])
const classTitle = ref('成绩列表')
const counts = ref('')
const resultsShown = ref(false)
const publicationShown = ref(false)
const busy = ref(false)
const publicationConfigured = ref(false)
const publicationStatus = ref('')
const startTime = ref('')
const endTime = ref('')
const showScore = ref(true)
const showRank = ref(true)
const showDetail = ref(false)
const gradesPage = ref(1)
const detailVisible = ref(false)
const detailTitle = ref('')
const attemptRows = ref(null)
const bandChart = ref([])
const bandMax = ref(0)
const questionChart = ref([])
const questionHint = ref('')
const { printDate, printReport } = useReportPrint()

const gradesPageCount = computed(() => Math.ceil(grades.value.length / 10))

function loadClassrooms() {
  const user = getLoginUser()
  get('/api/classroom/list?teacherId=' + user.userId).then((result) => {
    classrooms.value = result.data
  }).catch(() => {})
}

function onClassroomChange() {
  batches.value = []
  batchId.value = '0'
  resultsShown.value = false
  publicationShown.value = false
  status.value = '请查询所选课堂。'
}

async function loadGrades() {
  const query = new URLSearchParams({
    classroomId: classroomId.value,
    batchId: batchId.value,
    keyword: keyword.value,
    sortBy: sortBy.value
  })
  busy.value = true
  status.value = '正在查询成绩…'
  resultsShown.value = false
  publicationShown.value = false
  try {
    const result = await get('/api/grade/analysis?' + query.toString())
    activeClass.value = classroomId.value
    const data = result.data
    batches.value = data.batches
    const known = batchId.value === '0' || batches.value.some((batch) => String(batch.id) === batchId.value)
    batchId.value = known ? batchId.value : ''
    showGrades(data)
    showPublication(data.publication)
  } catch (error) {
    status.value = error.message
  } finally {
    busy.value = false
  }
}

function showGrades(data) {
  status.value = data.grades.length ? '' : '暂无符合条件的成绩。'
  const selected = classrooms.value.find((c) => String(c.id) === String(classroomId.value))
  classTitle.value = (selected ? selected.name : '') + ' · 成绩单'
  detailVisible.value = false
  counts.value = '学生 ' + data.grades.length + ' 人，重复提交标记 ' + data.grades.filter((row) => row.abnormal).length + ' 人。'
  resultRows.value = data.grades.map((row) => [row.account, row.name, row.rank, row.score + '/' + row.maxScore,
    row.correctRate + '%', row.abnormal ? '重复提交' : ''])
  grades.value = data.grades
  gradesPage.value = 1
  bandChart.value = Object.entries(data.bands).map(([name, count]) => ({ label: name, value: count, suffix: ' 人' }))
  bandMax.value = data.grades.length
  questionChart.value = data.questions.map((row) => ({ label: row.title + '（' + row.answerCount + ' 人）', value: row.correctRate, suffix: '%' }))
  questionHint.value = data.questions.length ? '' : '暂无逐题数据。'
  resultsShown.value = true
}

function openDetail(row) {
  detailTitle.value = row.name + ' · 逐题得分'
  attemptRows.value = row.details.map((item) => [item.title, item.choice, item.score + '/' + item.maxScore, item.duplicate ? '重复提交' : ''])
  detailVisible.value = true
}

function showPublication(value) {
  publicationStatus.value = value.classroomId
    ? '已配置公示 · ' + (value.batchId ? '批次 ' + value.batchId : '全部题目') + ' · ' + value.startTime + ' 至 ' + value.endTime
    : '当前课堂暂无公示。'
  startTime.value = (value.startTime || '').replace(' ', 'T')
  endTime.value = (value.endTime || '').replace(' ', 'T')
  showScore.value = value.showScore ?? true
  showRank.value = value.showRank ?? true
  showDetail.value = value.showDetail ?? false
  publicationConfigured.value = !!value.classroomId
  publicationShown.value = true
}

async function changePublication(url, method, payload) {
  const wasPublished = publicationConfigured.value
  busy.value = true
  let published = wasPublished
  try {
    if (method === 'PUT') {
      await put(url, payload)
    } else {
      await del(url)
    }
    published = method === 'PUT'
    showPublication(payload || {})
  } catch (error) {
    publicationStatus.value = error.message
  } finally {
    busy.value = false
    publicationConfigured.value = published
  }
}

async function savePublication() {
  if (!window.confirm('保存本课堂的公示范围和时间？')) return
  const payload = {
    classroomId: Number(activeClass.value),
    batchId: Number(batchId.value),
    startTime: startTime.value,
    endTime: endTime.value,
    showScore: showScore.value,
    showRank: showRank.value,
    showDetail: showDetail.value
  }
  await changePublication('/api/grade/publication', 'PUT', payload)
}

async function withdrawPublication() {
  if (!window.confirm('撤回后，学生将立即看不到本课堂的公示成绩。确定撤回？')) return
  await changePublication('/api/grade/publication?classroomId=' + activeClass.value, 'DELETE')
}

function downloadCsv() {
  reportCsv('班级成绩分析', headers, resultRows.value)
}

onMounted(loadClassrooms)
</script>

<template>
  <main class="container">
    <h1 class="page-title">成绩分析与公示</h1>
    <p class="print-date">{{ printDate }}</p>
    <form id="filters" class="card no-print" @submit.prevent="loadGrades">
      <div class="report-grid">
        <label>课堂<select id="classroom" class="input" required v-model="classroomId" :disabled="busy" @change="onClassroomChange"><option value="">请选择课堂</option><option v-for="c in classrooms" :key="c.id" :value="String(c.id)">{{ c.name }}</option></select></label>
        <label>答题批次<select id="batch" class="input" v-model="batchId" :disabled="busy"><option value="0">全部题目</option><option v-for="b in batches" :key="b.id" :value="String(b.id)">{{ '批次 ' + b.id + ' · ' + b.startTime }}</option></select></label>
        <label>学生账号或姓名<input id="keyword" class="input" type="search" v-model="keyword"></label>
        <label>排序<select id="sortBy" class="input" v-model="sortBy"><option value="score">总分</option><option value="rate">正确率</option><option value="abnormal">异常标记</option></select></label>
      </div>
      <p><button id="load" class="btn btn-primary" :disabled="busy">查询成绩</button></p>
    </form>
    <p id="status" role="status">{{ status }}</p>
    <section id="results" class="card" :hidden="!resultsShown">
      <h2 id="classTitle">{{ classTitle }}</h2>
      <div class="report-actions no-print">
        <button id="download" class="btn" :disabled="!resultRows.length" @click="downloadCsv">下载成绩 CSV</button>
        <button id="print" class="btn" @click="printReport">打印班级成绩单</button>
      </div>
      <p id="counts">{{ counts }}</p>
      <div class="report-scroll"><table class="table" id="grades">
        <thead>
          <tr><th scope="col">账号</th><th scope="col">姓名</th><th scope="col">班级排名</th><th scope="col">得分</th><th scope="col">正确率</th><th scope="col">异常</th><th scope="col">详情</th></tr>
        </thead>
        <tbody>
          <tr v-for="(row, index) in resultRows" :key="index" :class="{ 'outside-page': Math.floor(index / 10) + 1 !== gradesPage }">
            <td v-for="(cell, cellIndex) in row" :key="cellIndex">{{ cell }}</td>
            <td><button class="btn" @click="openDetail(grades[index])">逐题得分</button></td>
          </tr>
        </tbody>
      </table></div>
      <div id="pages" class="report-actions no-print">
        <template v-if="gradesPageCount > 1">
          <button class="btn" :disabled="gradesPage === 1" @click="gradesPage = gradesPage - 1">上一页</button>
          <span>第 {{ gradesPage }} / {{ gradesPageCount }} 页</span>
          <button class="btn" :disabled="gradesPage === gradesPageCount" @click="gradesPage = gradesPage + 1">下一页</button>
        </template>
      </div>
      <div id="detail" :hidden="!detailVisible">
        <h3 id="detailTitle">{{ detailTitle }}</h3>
        <div class="report-scroll"><table class="table" id="attempts">
          <template v-if="attemptRows !== null">
            <thead>
              <tr><th scope="col">题目</th><th scope="col">选择</th><th scope="col">得分</th><th scope="col">异常</th></tr>
            </thead>
            <tbody>
              <tr v-for="(row, index) in attemptRows" :key="index"><td v-for="(cell, cellIndex) in row" :key="cellIndex">{{ cell }}</td></tr>
            </tbody>
          </template>
        </table></div>
      </div>
      <div class="report-grid">
        <div><h3>学生正确率分布</h3><ul class="report-chart" id="bands">
          <li v-for="(row, index) in bandChart" :key="index" :title="row.label + ' ' + row.value + row.suffix"><span>{{ row.label }}</span><progress :max="bandMax || 1" :value="row.value" :aria-label="row.label"></progress><span>{{ row.value }}{{ row.suffix }}</span></li>
        </ul></div>
        <div><h3>逐题正确率</h3><ul class="report-chart" id="questions">
          <li v-for="(row, index) in questionChart" :key="index" :title="row.label + ' ' + row.value + row.suffix"><span>{{ row.label }}</span><progress :max="100" :value="row.value" :aria-label="row.label"></progress><span>{{ row.value }}{{ row.suffix }}</span></li>
        </ul><p id="questionHint">{{ questionHint }}</p></div>
      </div>
    </section>
    <form id="publication" class="card no-print" :hidden="!publicationShown" @submit.prevent="savePublication">
      <h2>成绩公示</h2>
      <p id="publicationStatus">{{ publicationStatus }}</p>
      <p>发布当前所选批次，学生在公示期内只能看到自己的成绩。</p>
      <div class="report-grid">
        <label>起始时间<input class="input" type="datetime-local" step="1" id="startTime" required v-model="startTime"></label>
        <label>结束时间<input class="input" type="datetime-local" step="1" id="endTime" required v-model="endTime"></label>
      </div>
      <p>
        <label><input type="checkbox" id="showScore" v-model="showScore"> 分数</label>
        <label><input type="checkbox" id="showRank" v-model="showRank"> 排名</label>
        <label><input type="checkbox" id="showDetail" v-model="showDetail"> 逐题得分</label>
      </p>
      <div class="report-actions">
        <button class="btn btn-primary" id="publish" :disabled="busy">保存公示</button>
        <button class="btn" id="withdraw" type="button" :disabled="busy || !publicationConfigured" @click="withdrawPublication">撤回公示</button>
      </div>
    </form>
  </main>
</template>
